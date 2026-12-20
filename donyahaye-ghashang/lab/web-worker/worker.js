/* Runs ChunkGen off the main thread and ships the result back with transferable
 * buffers, so the main thread only copies references — never arrays. */
importScripts('chunkgen.js');

self.onmessage = function (e) {
  var d = e.data;
  if (!d || d.cmd !== 'gen') return;
  var list = d.chunks, i = 0;

  function pump() {
    var t0 = Date.now();
    /* pace the messages: one burst every ~8 ms keeps the main thread's message
       queue short, otherwise the worker starves the frame loop by flooding it */
    while (i < list.length && Date.now() - t0 < 8) {
      var c = list[i++];
      var out = ChunkGen.make(c[0], c[1]);
      self.postMessage({
        type: 'chunk', cx: c[0], cz: c[1], avg: out.avg,
        heights: out.heights, trees: out.trees, boxes: out.boxes
      }, [out.heights.buffer, out.trees.buffer, out.boxes.buffer]);
    }
    if (i < list.length) setTimeout(pump, 0);
    else self.postMessage({ type: 'done' });
  }
  pump();
};
