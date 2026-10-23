import { readdir, readFile } from 'node:fs/promises';
import { createRequire } from 'node:module';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

// Use the installed proxy without modifying the npm cache.
const projectRoot = fileURLToPath(new URL('../', import.meta.url));
const cacheRoot = join(process.env.LOCALAPPDATA, 'npm-cache', '_npx');
let gatewayPath;
for (const entry of await readdir(cacheRoot)) {
  const packageRoot = join(cacheRoot, entry, 'node_modules', '@srbhptl39', 'mcp-superassistant-proxy');
  try {
    const pkg = JSON.parse(await readFile(join(packageRoot, 'package.json'), 'utf8'));
    if (pkg.version === '0.1.8') {
      gatewayPath = join(packageRoot, 'dist', 'gateways', 'configToSse.js');
      break;
    }
  } catch (error) {
    if (error.code !== 'ENOENT') throw error;
  }
}
if (!gatewayPath) {
  throw new Error('Proxy 0.1.8 is missing. Run: npx.cmd -y @srbhptl39/mcp-superassistant-proxy@0.1.8 --help');
}

let source = await readFile(gatewayPath, 'utf8');
const declaration = "    const server = new Server({ name: 'mcp-superassistant-proxy', version: getVersion() }, { capabilities: {} });";
const connection = '        await server.connect(sseTransport);';
const requestHandler = 'const response = await serverManager.handleRequest(msg);';
if ([declaration, connection, requestHandler].some((marker) => source.split(marker).length !== 2)) {
  throw new Error('Unexpected proxy source; compatibility fixes were not applied.');
}
source = source.replace(declaration, '').replace(connection, `        ${declaration.trim()}
        try {
            await server.connect(sseTransport);
        } catch (error) {
            logger.error('SSE connection failed:', error);
            await server.close().catch(() => {});
            if (!res.headersSent) res.status(500);
            res.end();
            return;
        }`);
// Chrome MV3 blocks the extension's dynamic output-schema validator (issue #199).
// Strip only discovery metadata; keep input schemas and tool results intact.
source = source.replace(requestHandler, `${requestHandler}
                    if (msg.method === 'tools/list' && Array.isArray(response.result?.tools)) {
                        response.result.tools = response.result.tools.map(({ outputSchema, ...tool }) => tool);
                    }`);
// Await sends so disconnect errors are handled by the existing request catch.
source = source.replaceAll('sseTransport.send(response);', 'await sseTransport.send(response);')
  .replace('                    sseTransport.send(errorResponse);',
    "                    await sseTransport.send(errorResponse).catch((error) => logger.debug('Client disconnected:', error));");
const requireFromProxy = createRequire(gatewayPath);
source = source.replace(/from '([^']+)'/g, (_, specifier) => {
  const target = specifier.startsWith('.')
    ? resolve(dirname(gatewayPath), specifier)
    : requireFromProxy.resolve(specifier);
  return `from '${pathToFileURL(target).href}'`;
});
const { configToSse } = await import(`data:text/javascript;base64,${Buffer.from(source).toString('base64')}`);
const port = Number(process.env.MCP_PORT || 3006);
if (!Number.isInteger(port) || port < 1 || port > 65535) throw new Error('Invalid MCP_PORT');
const logger = {
  info: (...args) => console.log('[mcp]', ...args),
  error: (...args) => console.error('[mcp]', ...args),
  warn: (...args) => console.warn('[mcp]', ...args),
  debug: (...args) => { if (process.env.MCP_DEBUG === '1') console.log('[mcp:debug]', ...args); },
};
await configToSse({
  configPath: resolve(process.env.MCP_CONFIG_PATH || join(projectRoot, 'config.json')),
  port,
  host: '127.0.0.1',
  baseUrl: '',
  ssePath: '/sse',
  messagePath: '/message',
  logger,
  corsOrigin: '*',
  healthEndpoints: ['/health'],
  headers: {},
});
