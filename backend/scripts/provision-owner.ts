import { execFileSync } from 'node:child_process';
import path from 'node:path';
import { OFFICIAL_OWNER_EMAIL_NORM } from '../src/security';

function parseArgs(): { targetFlag: '--local' | '--remote'; persistTo: string | null } {
  const args = process.argv.slice(2);
  const isRemote = args.includes('--remote');
  const persistIdx = args.indexOf('--persist-to');
  const persistTo = persistIdx >= 0 && args[persistIdx + 1] ? args[persistIdx + 1]! : null;
  return {
    targetFlag: isRemote ? '--remote' : '--local',
    persistTo,
  };
}

function runD1SqlBatch(
  sql: string,
  targetFlag: '--local' | '--remote',
  persistTo: string | null
): Array<Array<Record<string, unknown>>> {
  const backendDir = path.resolve(import.meta.dirname, '..');
  const wranglerBin = path.join(backendDir, 'node_modules', '.bin', 'wrangler');
  const cmdArgs = [
    'd1',
    'execute',
    'savanna-strike-db',
    targetFlag,
    ...(persistTo ? ['--persist-to', persistTo] : []),
    '--json',
    '--command',
    sql,
  ];

  const stdout = execFileSync(wranglerBin, cmdArgs, {
    cwd: backendDir,
    env: { ...process.env, CI: 'true' },
    encoding: 'utf8',
    stdio: ['ignore', 'pipe', 'pipe'],
  });

  const parsed = JSON.parse(stdout) as Array<{ results?: Array<Record<string, unknown>> }>;
  return parsed.map((entry) => entry.results ?? []);
}

function main(): void {
  const { targetFlag, persistTo } = parseArgs();

  const existingBatches = runD1SqlBatch(
    `SELECT id, username, email_norm, role, is_banned FROM users WHERE email_norm = '${OFFICIAL_OWNER_EMAIL_NORM}' LIMIT 1;`,
    targetFlag,
    persistTo
  );
  const existingRows = existingBatches[0] ?? [];

  if (existingRows.length === 0) {
    console.error(
      `[FAIL-CLOSED] No registered user found with owner email (${OFFICIAL_OWNER_EMAIL_NORM}) in ${targetFlag} D1.\n` +
        'Register the owner account normally via POST /auth/register first, then re-run this provisioning script.'
    );
    process.exit(1);
  }

  const owner = existingRows[0]!;
  if (Number(owner.is_banned ?? 0) === 1) {
    console.error('[FAIL-CLOSED] Owner account is marked as banned. Refusing to provision admin role.');
    process.exit(1);
  }

  // Demote any stray non-owner admin accounts, promote ONLY the official owner account, and verify
  const updateBatches = runD1SqlBatch(
    [
      `UPDATE users SET role = 'player' WHERE role = 'admin' AND (email_norm IS NULL OR email_norm != '${OFFICIAL_OWNER_EMAIL_NORM}');`,
      `UPDATE users SET role = 'admin' WHERE email_norm = '${OFFICIAL_OWNER_EMAIL_NORM}' AND is_banned = 0;`,
      `SELECT id, username, email_norm, role FROM users WHERE role = 'admin';`,
    ].join('\n'),
    targetFlag,
    persistTo
  );

  const verifyAdmins = updateBatches[updateBatches.length - 1] ?? [];

  if (
    verifyAdmins.length !== 1 ||
    String(verifyAdmins[0]?.email_norm ?? '').toLowerCase() !== OFFICIAL_OWNER_EMAIL_NORM
  ) {
    console.error('[FAIL-CLOSED] Owner provisioning verification failed.');
    process.exit(1);
  }

  console.log(
    JSON.stringify(
      {
        ok: true,
        target: targetFlag,
        ownerId: verifyAdmins[0]!.id,
        ownerUsername: verifyAdmins[0]!.username,
        ownerEmail: verifyAdmins[0]!.email_norm,
        role: verifyAdmins[0]!.role,
      },
      null,
      2
    )
  );
}

main();
