// The only place that reads the time or waits, so the tests can set both.

export const MINUTE = 60_000;

export const clock = {
  now: (): number => Date.now(),
  sleep: (ms: number): Promise<void> => new Promise((done) => setTimeout(done, ms)),
};
