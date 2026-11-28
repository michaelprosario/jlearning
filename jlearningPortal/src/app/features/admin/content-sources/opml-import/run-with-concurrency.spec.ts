import { runWithConcurrency } from './run-with-concurrency';

const tick = () => new Promise((resolve) => setTimeout(resolve));

describe('runWithConcurrency', () => {
  it('never runs more than the limit at once and processes every item in order', async () => {
    let running = 0;
    let peak = 0;
    const started: number[] = [];
    await runWithConcurrency([1, 2, 3, 4, 5, 6, 7], 3, async (n) => {
      started.push(n);
      running++;
      peak = Math.max(peak, running);
      await tick();
      running--;
    });
    expect(peak).toBe(3);
    expect(started).toEqual([1, 2, 3, 4, 5, 6, 7]);
  });

  it('starts nothing new once aborted, but lets running items finish', async () => {
    const controller = new AbortController();
    const finished: number[] = [];
    await runWithConcurrency(
      [1, 2, 3, 4, 5],
      2,
      async (n) => {
        if (n === 2) {
          controller.abort();
        }
        await tick();
        finished.push(n);
      },
      controller.signal,
    );
    expect(finished.sort()).toEqual([1, 2]);
  });

  it('keeps going when a worker throws', async () => {
    const done: number[] = [];
    await runWithConcurrency([1, 2, 3], 1, async (n) => {
      if (n === 2) {
        throw new Error('boom');
      }
      done.push(n);
    });
    expect(done).toEqual([1, 3]);
  });

  it('resolves at once for an empty list', async () => {
    await expect(runWithConcurrency([], 3, async () => undefined)).resolves.toBeUndefined();
  });
});
