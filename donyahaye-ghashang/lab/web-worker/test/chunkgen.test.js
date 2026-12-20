/* The generator must be deterministic, or the worker and the main thread would
 * disagree about the world. */
var assert = require('assert');
var ChunkGen = require('../chunkgen.js');

var a = ChunkGen.make(3, 7);
var b = ChunkGen.make(3, 7);

assert.strictEqual(a.heights.length, ChunkGen.SAMPLES * ChunkGen.SAMPLES);
assert.strictEqual(a.trees.length, ChunkGen.TREES * 3);
assert.strictEqual(a.boxes.length, ChunkGen.BOXES * 6);

for (var i = 0; i < a.heights.length; i++) {
  assert.strictEqual(a.heights[i], b.heights[i], 'height ' + i + ' differs');
}
for (var j = 0; j < a.trees.length; j++) {
  assert.strictEqual(a.trees[j], b.trees[j], 'tree ' + j + ' differs');
}
assert.ok(a.heights instanceof Float32Array);
assert.strictEqual(a.avg, b.avg);

var c = ChunkGen.make(4, 7);
assert.notStrictEqual(a.avg, c.avg, 'different chunks must differ');

console.log('chunkgen ok — deterministic, ' + a.heights.length + ' heights, avg ' + a.avg.toFixed(2));
