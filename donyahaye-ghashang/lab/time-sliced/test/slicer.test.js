/* Deterministic tests: a fake clock makes the budget measurable without a browser. */
var assert = require('assert');
var TimeSlicer = require('../slicer.js');

function fakeClock(stepMs) {
  var t = 0;
  return function () { t += stepMs; return t; };
}

// 1. every task finishes, and no frame exceeds the budget
(function () {
  var s = new TimeSlicer({ budgetMs: 4, clock: fakeClock(0.1) });
  var done = 0, TOTAL = 60;
  for (var i = 0; i < TOTAL; i++) {
    s.add((function (n) {
      return (function* () {
        for (var k = 0; k < 25; k++) yield k;   // 25 small steps per task
        done++;
      })();
    })(i));
  }
  var frames = 0, worst = 0;
  while (!s.idle() && frames < 10000) {
    var spent = s.tick();
    if (spent > worst) worst = spent;
    frames++;
  }
  assert.strictEqual(done, TOTAL, 'all tasks finished');
  assert.ok(worst <= 4.2, 'worst frame within budget, got ' + worst);
  assert.ok(frames > 1, 'work really was spread over frames, frames=' + frames);
  assert.strictEqual(s.stats.done, TOTAL);
  console.log('ok 1 — ' + TOTAL + ' tasks over ' + frames + ' frames, worst ' + worst.toFixed(2) + ' ms');
})();

// 2. round robin: a long task cannot starve a short one behind it
(function () {
  var s = new TimeSlicer({ budgetMs: 4, clock: fakeClock(0.1) });
  var shortDone = false;
  s.add((function* () { for (var i = 0; i < 500; i++) yield i; })());
  s.add((function* () { yield 1; shortDone = true; })());
  var guard = 0;
  while (!shortDone && guard++ < 200) s.tick();
  assert.ok(shortDone, 'short task completed early');
  console.log('ok 2 — short task finished after ' + guard + ' frames');
})();

// 3. a task that throws does not kill the scheduler
(function () {
  var s = new TimeSlicer({ budgetMs: 4, clock: fakeClock(0.1) });
  var after = false;
  s.add((function* () { yield 1; throw new Error('boom'); })());
  s.add((function* () { yield 1; after = true; })());
  var guard = 0;
  while (!s.idle() && guard++ < 200) s.tick();
  assert.ok(after, 'scheduler kept going after a throwing task');
  console.log('ok 3 — throwing task isolated');
})();

console.log('all slicer tests passed');
