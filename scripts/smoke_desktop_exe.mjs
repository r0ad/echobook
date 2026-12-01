#!/usr/bin/env node
// smoke_desktop_exe.mjs — 启动已构建的 Tauri 可执行文件并断言进程存活。
// 只回答「起来后不会立刻崩」，不证明界面渲染正确；UI 正确性由 Playwright 覆盖。
import { spawn, spawnSync } from 'node:child_process';
import { existsSync, readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import process from 'node:process';

const args = process.argv.slice(2);
let exe = null;
let waitMs = 6000;
let logPath = null;
let requireLog = false;
const childArgs = [];

for (let i = 0; i < args.length; i += 1) {
  const a = args[i];
  if (a === '--exe') { exe = args[++i] ?? null; continue; }
  if (a.startsWith('--exe=')) { exe = a.slice('--exe='.length); continue; }
  if (a === '--wait-ms') { waitMs = Number(args[++i] ?? waitMs); continue; }
  if (a.startsWith('--wait-ms=')) { waitMs = Number(a.slice('--wait-ms='.length)); continue; }
  if (a === '--child-arg') { childArgs.push(args[++i] ?? ''); continue; }
  if (a === '--child-arg=') { childArgs.push(a.slice('--child-arg='.length)); continue; }
  if (a === '--log') { logPath = args[++i] ?? null; continue; }
  if (a.startsWith('--log=')) { logPath = a.slice('--log='.length); continue; }
  if (a === '--require-log') { requireLog = true; continue; }
  if (a === '--help' || a === '-h') {
    console.log('用法: node scripts/smoke_desktop_exe.mjs [--exe <path>] [--wait-ms <ms>] [--log <path>] [--require-log] [--child-arg <arg>]');
    process.exit(0);
  }
  console.error(`FAIL: unknown argument ${a}`);
  process.exit(64);
}

const defaultExe = resolve(process.cwd(), 'app/src-tauri/target/release/echobook.exe');
const target = exe ? resolve(exe) : defaultExe;

if (!existsSync(target)) {
  console.log(`SKIP: desktop executable not found: ${target}`);
  process.exit(2);
}
if (!Number.isFinite(waitMs) || waitMs < 500) {
  console.error('FAIL: --wait-ms must be >= 500');
  process.exit(64);
}

function defaultLogPath() {
  if (process.platform === 'win32') {
    const base = process.env.LOCALAPPDATA || process.env.TEMP || '.';
    return join(base, 'EchoBook', 'logs', 'startup.log');
  }
  return join(process.env.HOME || '.', '.local', 'share', 'EchoBook', 'logs', 'startup.log');
}

function readLogTail(path, maxLines = 12) {
  if (!existsSync(path)) return '';
  const lines = readFileSync(path, 'utf8').trimEnd().split(/\r?\n/);
  return lines.slice(-maxLines).join('\n');
}

const child = spawn(target, childArgs, { stdio: 'ignore', windowsHide: false });
let exited = false;
let detail = '';

child.on('error', (err) => {
  exited = true;
  detail = `spawn error: ${err.message}`;
});
child.on('exit', (code, signal) => {
  exited = true;
  detail = `exit code=${code} signal=${signal}`;
});

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
await sleep(waitMs);

if (exited || child.exitCode !== null || child.signalCode) {
  // DSH 沙箱内的子进程无法创建 WebView2 的用户数据目录（%LOCALAPPDATA%\...\EBWebView），
  // Tauri 会在 setup 阶段 panic 并以 101 退出。这不是构建坏了，需要到普通终端/桌面验证。
  if (child.exitCode === 101 && process.env.DSH_SESSION_ID) {
    console.log('SKIP: running inside DSH sandbox; WebView2 cannot create its user-data folder (exit 101).');
    const sandboxLog = logPath ? resolve(logPath) : defaultLogPath();
    const tail = readLogTail(sandboxLog);
    if (tail) console.log(`log tail (${sandboxLog}):\n${tail}`);
    console.log('      Run this script from a normal terminal or double-click the built executable to verify launch.');
    process.exit(2);
  }
  console.error(`FAIL: desktop process did not stay alive after ${waitMs}ms (${detail || `exitCode=${child.exitCode}`})`);
  process.exit(1);
}

// 清理：Windows 需要杀进程树，否则 WebView2 子进程可能残留。
if (process.platform === 'win32') {
  spawnSync('taskkill', ['/pid', String(child.pid), '/T', '/F'], { stdio: 'ignore' });
} else {
  child.kill('SIGTERM');
  await sleep(1500);
  if (child.exitCode === null) child.kill('SIGKILL');
}

const effectiveLog = logPath ? resolve(logPath) : defaultLogPath();
if (requireLog) {
  if (!existsSync(effectiveLog)) {
    console.error(`FAIL: startup log not found: ${effectiveLog}`);
    process.exit(1);
  }
  const content = readFileSync(effectiveLog, 'utf8');
  if (!content.includes('setup ok')) {
    console.error(`FAIL: startup log has no "setup ok": ${effectiveLog}`);
    console.error(readLogTail(effectiveLog));
    process.exit(1);
  }
  console.log(`log ok: ${effectiveLog} contains setup ok`);
}

console.log(`OK: desktop process alive for ${waitMs}ms: ${target}`);
process.exit(0);
