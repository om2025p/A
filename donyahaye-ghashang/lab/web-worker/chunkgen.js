/* Shared chunk generator: the same code runs on the main thread and inside the
 * worker, so both paths must produce byte-identical output. */
(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.ChunkGen = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  var SAMPLES = 48, TREES = 90, BOXES = 140;

  function hash(x, z) {
    var h = Math.sin(x * 12.9898 + z * 78.233) * 43758.5453;
    return h - Math.floor(h);
  }

  function make(cx, cz) {
    var heights = new Float32Array(SAMPLES * SAMPLES);
    var i, j, k, sum = 0;
    for (i = 0; i < SAMPLES; i++) {
      for (j = 0; j < SAMPLES; j++) {
        var x = cx * SAMPLES + i, z = cz * SAMPLES + j;
        var h = Math.sin(x * 0.11) * Math.cos(z * 0.13) * 40
              + Math.sin((x + z) * 0.037) * 90 + hash(x, z) * 6;
        heights[i * SAMPLES + j] = h;
        sum += h;
      }
    }
    var trees = new Float32Array(TREES * 3);
    for (k = 0; k < TREES; k++) {
      trees[k * 3] = hash(cx * 31 + k, cz * 17) * SAMPLES;
      trees[k * 3 + 1] = hash(cx * 7 + k, cz * 41) * SAMPLES;
      trees[k * 3 + 2] = 0.6 + hash(cx + k, cz + k) * 0.8;
    }
    var boxes = new Float32Array(BOXES * 6);
    for (k = 0; k < BOXES; k++) {
      boxes[k * 6] = hash(cx + k, cz) * SAMPLES;
      boxes[k * 6 + 1] = 0;
      boxes[k * 6 + 2] = hash(cx, cz + k) * SAMPLES;
      boxes[k * 6 + 3] = 2; boxes[k * 6 + 4] = 3; boxes[k * 6 + 5] = 2;
    }
    return { heights: heights, trees: trees, boxes: boxes, avg: sum / (SAMPLES * SAMPLES) };
  }

  return { make: make, SAMPLES: SAMPLES, TREES: TREES, BOXES: BOXES };
});
