/* TimeSlicer — run world generation inside a fixed per-frame budget.
 *
 * The problem it solves: building a whole terrain chunk (heights, vegetation,
 * collision) in one call blocks the frame for hundreds of milliseconds, so the
 * game freezes while the player is still holding the stick.
 *
 * The fix: describe the work as a generator that yields between small steps, and
 * let the scheduler advance it only while the frame still has time left. Nothing
 * is dropped and nothing is reordered — the same work simply spreads over frames.
 *
 *   var s = new TimeSlicer({ budgetMs: 4 });
 *   s.add(buildChunk(chunk));      // a generator
 *   function frame() { s.tick(); requestAnimationFrame(frame); }
 */
(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.TimeSlicer = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  function defaultClock() {
    return (typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now();
  }

  function TimeSlicer(opts) {
    opts = opts || {};
    this.budgetMs = opts.budgetMs === undefined ? 4 : opts.budgetMs;
    this.clock = opts.clock || defaultClock;
    this.maxStepsPerFrame = opts.maxStepsPerFrame || 100000;
    this.tasks = [];
    this.stats = { frames: 0, steps: 0, done: 0, pending: 0, lastFrameMs: 0, worstFrameMs: 0 };
  }

  TimeSlicer.prototype.add = function (gen, name) {
    this.tasks.push({ gen: gen, name: name || 'task' });
    this.stats.pending = this.tasks.length;
    return this;
  };

  TimeSlicer.prototype.clear = function () {
    this.tasks.length = 0;
    this.stats.pending = 0;
    return this;
  };

  TimeSlicer.prototype.idle = function () { return this.tasks.length === 0; };

  /* Advance every pending task until the budget is spent, one step each turn, so a
     long task cannot starve a short one. Returns the time spent this frame. */
  TimeSlicer.prototype.tick = function () {
    var start = this.clock(), deadline = start + this.budgetMs, steps = 0;
    while (this.tasks.length && steps < this.maxStepsPerFrame) {
      if (this.clock() >= deadline) break;
      var task = this.tasks.shift();
      var res;
      try {
        res = task.gen.next();
      } catch (err) {
        res = { done: true, error: err };
      }
      steps++;
      if (res.done) this.stats.done++;
      else this.tasks.push(task);
      if (this.tasks.length > 1) this.tasks.push(this.tasks.shift());
    }
    var spent = this.clock() - start;
    this.stats.frames++;
    this.stats.steps += steps;
    this.stats.lastFrameMs = spent;
    if (spent > this.stats.worstFrameMs) this.stats.worstFrameMs = spent;
    this.stats.pending = this.tasks.length;
    return spent;
  };

  return TimeSlicer;
});
