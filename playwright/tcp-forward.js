/* ── Header ───────────────────────────────────────────────────────────────────
 * Description: Forwards TCP connections from local ports of pw-runner to containers of the e2e stack, so the
 *   browser in the network namespace of pw-runner reaches the application and the storage under the same
 *   localhost addresses the application hands out; it works on TCP and knows nothing about the protocol.
 * Usage: run inside pw-runner by `playwright/run.sh` when PW_FORWARD is set:
 *   node tcp-forward.js <listenPort>:<targetHost>:<targetPort> [<listenPort>:<targetHost>:<targetPort> ...]
 * Uses: node (net).
 * Env: None.
 * Input: one listenPort:targetHost:targetPort argument for every forward.
 * Outputs: listening sockets on 127.0.0.1; no files.
 * Returns: runs until it is killed.
 * ────────────────────────────────────────────────────────────────────────── */
const net = require('net');

for (const spec of process.argv.slice(2)) {
  const [listenPort, host, port] = spec.split(':');
  net.createServer(client => {
    const upstream = net.connect(Number(port), host);
    const close = () => { client.destroy(); upstream.destroy(); };
    client.pipe(upstream).pipe(client);
    client.on('error', close);
    upstream.on('error', close);
  }).listen(Number(listenPort), '127.0.0.1');
}
