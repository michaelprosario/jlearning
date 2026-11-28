/**
 * Runs `worker` over `items`, at most `limit` at a time, in order. Once `signal` is aborted no new
 * item starts; items already running finish. Resolves when every started item has settled.
 * A worker that throws doesn't stop the others; handle errors inside the worker.
 */
export async function runWithConcurrency<T>(
  items: readonly T[],
  limit: number,
  worker: (item: T) => Promise<void>,
  signal?: AbortSignal,
): Promise<void> {
  let next = 0;
  const lane = async (): Promise<void> => {
    while (next < items.length && !signal?.aborted) {
      const item = items[next++];
      try {
        await worker(item);
      } catch {
        // The worker reports its own failures.
      }
    }
  };
  const lanes = Array.from({ length: Math.max(1, Math.min(limit, items.length)) }, lane);
  await Promise.all(lanes);
}
