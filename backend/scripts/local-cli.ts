import { type ChildProcess, execFile, execFileSync, spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { promisify } from 'node:util';

const execFileAsync = promisify(execFile);

export const BACKEND_ROOT = path.resolve(import.meta.dirname, '..');

interface PackageJsonWithBin {
  bin?: string | Record<string, string>;
}

export interface SubprocessOutput {
  stdout: string;
  stderr: string;
}

export interface SubprocessFailureError extends Error {
  stdout: string;
  stderr: string;
  status: number | null;
  signal: NodeJS.Signals | null;
}

export interface LocalCliExecOptions {
  cwd?: string;
  env?: NodeJS.ProcessEnv;
}

function asText(value: unknown): string {
  if (typeof value === 'string') return value;
  if (Buffer.isBuffer(value)) return value.toString('utf8');
  return '';
}

function buildSubprocessError(
  label: string,
  err: unknown
): SubprocessFailureError {
  const raw = err as {
    message?: string;
    status?: number | null;
    code?: number | string | null;
    signal?: NodeJS.Signals | null;
    stdout?: unknown;
    stderr?: unknown;
  };
  const stdout = asText(raw?.stdout).trim();
  const stderr = asText(raw?.stderr).trim();
  const status = typeof raw?.status === 'number'
    ? raw.status
    : typeof raw?.code === 'number'
      ? raw.code
      : null;
  const signal = raw?.signal ?? null;

  const details: string[] = [
    `Subprocess failed: ${label} (status=${status ?? 'unknown'}, signal=${signal ?? 'none'})`,
  ];
  if (raw?.message) details.push(`Error: ${raw.message}`);
  if (stdout) details.push(`--- stdout ---\n${stdout}`);
  if (stderr) details.push(`--- stderr ---\n${stderr}`);

  const wrapped = new Error(details.join('\n'), { cause: err }) as SubprocessFailureError;
  wrapped.name = 'SubprocessFailureError';
  wrapped.stdout = stdout;
  wrapped.stderr = stderr;
  wrapped.status = status;
  wrapped.signal = signal;
  return wrapped;
}

/**
 * Resolves the JavaScript CLI entry point from the local backend `node_modules`
 * directory (never falling back to global installations) so it can be executed
 * directly with `process.execPath` across Windows, macOS, and Linux, including
 * paths containing spaces.
 */
export function resolveLocalCliEntry(
  packageName: string,
  binName: string = packageName,
  backendRoot: string = BACKEND_ROOT
): string {
  const pkgDir = path.join(backendRoot, 'node_modules', ...packageName.split('/'));
  const pkgJsonPath = path.join(pkgDir, 'package.json');

  if (!fs.existsSync(pkgJsonPath)) {
    throw new Error(
      `Local package "${packageName}" was not found at "${pkgJsonPath}". Run "npm install" inside "${backendRoot}".`
    );
  }

  const pkg = JSON.parse(fs.readFileSync(pkgJsonPath, 'utf8')) as PackageJsonWithBin;
  let relativeBin: string | undefined;

  if (typeof pkg.bin === 'string') {
    relativeBin = pkg.bin;
  } else if (pkg.bin && typeof pkg.bin === 'object') {
    relativeBin = pkg.bin[binName] ?? Object.values(pkg.bin)[0];
  }

  if (!relativeBin) {
    throw new Error(`Package "${packageName}" at "${pkgJsonPath}" does not declare a "bin" entry.`);
  }

  const resolvedEntry = path.resolve(pkgDir, relativeBin);
  if (!fs.existsSync(resolvedEntry)) {
    throw new Error(`Resolved CLI entry for "${packageName}" does not exist: "${resolvedEntry}".`);
  }

  if (!/\.(?:js|mjs|cjs)$/i.test(resolvedEntry)) {
    throw new Error(
      `CLI entry for "${packageName}" is not a Node.js script ("${resolvedEntry}"). Refusing non-JS invocation.`
    );
  }

  return resolvedEntry;
}

export function execLocalCliSync(
  packageName: string,
  args: readonly string[],
  options: LocalCliExecOptions = {}
): SubprocessOutput {
  const entry = resolveLocalCliEntry(packageName, packageName, BACKEND_ROOT);
  const cwd = options.cwd ?? BACKEND_ROOT;

  try {
    const stdout = execFileSync(process.execPath, [entry, ...args], {
      cwd,
      env: { ...process.env, CI: 'true', ...options.env },
      encoding: 'utf8',
      maxBuffer: 10 * 1024 * 1024,
      stdio: ['ignore', 'pipe', 'pipe'],
      windowsHide: true,
    });
    return { stdout: stdout ?? '', stderr: '' };
  } catch (err) {
    throw buildSubprocessError(`${packageName} ${args.join(' ')}`, err);
  }
}

export async function execLocalCliAsync(
  packageName: string,
  args: readonly string[],
  options: LocalCliExecOptions = {}
): Promise<SubprocessOutput> {
  const entry = resolveLocalCliEntry(packageName, packageName, BACKEND_ROOT);
  const cwd = options.cwd ?? BACKEND_ROOT;

  try {
    const result = await execFileAsync(process.execPath, [entry, ...args], {
      cwd,
      env: { ...process.env, CI: 'true', ...options.env },
      encoding: 'utf8',
      maxBuffer: 10 * 1024 * 1024,
      windowsHide: true,
    });
    return {
      stdout: result.stdout ?? '',
      stderr: result.stderr ?? '',
    };
  } catch (err) {
    throw buildSubprocessError(`${packageName} ${args.join(' ')}`, err);
  }
}

export function spawnLocalCli(
  packageName: string,
  args: readonly string[],
  options: LocalCliExecOptions = {}
): ChildProcess {
  const entry = resolveLocalCliEntry(packageName, packageName, BACKEND_ROOT);
  const cwd = options.cwd ?? BACKEND_ROOT;

  return spawn(process.execPath, [entry, ...args], {
    cwd,
    env: { ...process.env, CI: 'true', ...options.env },
    detached: process.platform !== 'win32',
    stdio: ['ignore', 'pipe', 'pipe'],
    windowsHide: true,
  });
}

export async function terminateChildProcessTree(proc: ChildProcess | null): Promise<void> {
  if (!proc || !proc.pid) return;

  proc.stdout?.destroy();
  proc.stderr?.destroy();

  if (process.platform === 'win32') {
    try {
      execFileSync('taskkill', ['/pid', String(proc.pid), '/T', '/F'], {
        stdio: 'ignore',
        windowsHide: true,
      });
    } catch {
      try {
        proc.kill('SIGKILL');
      } catch {
        // ignore if already exited
      }
    }
    await new Promise((r) => setTimeout(r, 200));
    return;
  }

  try {
    process.kill(-proc.pid, 'SIGTERM');
  } catch {
    // ignore if already exited
  }
  await new Promise((r) => setTimeout(r, 300));
  try {
    process.kill(-proc.pid, 'SIGKILL');
  } catch {
    // ignore if already exited
  }
}
