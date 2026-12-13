// Mocha's default 2 s per-test limit is shorter than the real-time waits some browser tests need
// (OGSynthOutputWebTest waits up to 10 s for the AudioContext clock on a slow CI browser). When it
// trips, Gradle only prints a bare "Error". Keep this above the longest wait a test bounds itself to.
config.client = config.client || {};
config.client.mocha = Object.assign({}, config.client.mocha, { timeout: 20000 });
