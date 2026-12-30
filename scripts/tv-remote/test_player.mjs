import {test} from 'node:test';
import assert from 'node:assert/strict';
import {AnnexB, stream} from './player.mjs';

// Minimal synthetic NAL headers, including a split picture and escaped zeroes.
const idr = [
  0, 0, 0, 1, 0x67, 0x42, 0xc0, 0x29, 0x93,
  0, 0, 0, 1, 0x68, 0x50, 0x73,
  0, 0, 1, 0x65, 0x80, 0, 0, 3, 1, 0x89,
  0, 0, 1, 0x65, 0x41, 0x33, 0x77, 0x88
];
const delta = [0, 0, 1, 0x41, 0x80, 0x45, 0xaa];
const second = [0, ...delta];
const sample = Uint8Array.from([...idr, ...delta, ...second]);

test('arbitrary pipe chunks preserve SPS, PPS, IDR and multiple slices', () => {
  for (let split = 1; split <= sample.length; split++) {
    const pictures = [];
    const reader = new AnnexB((data, key, codec) => pictures.push([[...data], key, codec]));
    for (let i = 0; i < sample.length; i += split) reader.push(sample.subarray(i, i + split));
    reader.flush();
    reader.flush();
    assert.deepEqual(pictures, [
      [idr, true, 'avc1.42c029'],
      [delta, false, 'avc1.42c029'],
      [second, false, 'avc1.42c029']
    ]);
  }
});

test('idle intervals preserve decoder configuration and incomplete headers', () => {
  const pictures = [];
  const reader = new AnnexB((data, key, codec) => pictures.push([data.length, key, codec]));
  reader.push(sample.subarray(0, 9));
  reader.flush();
  reader.push(sample.subarray(9, idr.length));
  reader.flush();
  reader.push(Uint8Array.from(delta));
  reader.flush();
  assert.deepEqual(pictures, [[idr.length, true, 'avc1.42c029'], [delta.length, false, 'avc1.42c029']]);
  assert.throws(() => reader.push(new Uint8Array(4 * 1024 * 1024 + 1)), /volumineuse/);
});

function fakePlayer(t, queue) {
  const calls = {received: 0, drawn: 0, closed: 0, chunks: []};
  const globals = {VideoDecoder: globalThis.VideoDecoder, EncodedVideoChunk: globalThis.EncodedVideoChunk};
  t.after(() => Object.assign(globalThis, globals));
  globalThis.VideoDecoder = class {
    state = 'unconfigured';
    decodeQueueSize = queue;
    constructor({output}) { this.output = output; }
    configure(config) { calls.config = config; this.state = 'configured'; }
    decode(chunk) {
      calls.chunks.push([chunk.type, chunk.timestamp, ...chunk.data]);
      this.output({close: () => { calls.closed++; }});
    }
    close() { calls.stopped = true; }
  };
  globalThis.EncodedVideoChunk = class {
    constructor(chunk) { Object.assign(this, chunk); }
  };
  t.mock.method(globalThis, 'fetch', async (path, {signal}) => {
    calls.path = path;
    calls.signal = signal;
    return new Response(sample);
  });
  return calls;
}

test('the decoder consumes access units in order and releases all frames at EOF', async t => {
  const calls = fakePlayer(t, 0);
  assert.equal(await stream(() => calls.received++, () => calls.drawn++), true);
  assert.equal(calls.path, './video');
  assert.deepEqual(calls.config, {codec: 'avc1.42c029', optimizeForLatency: true});
  assert.deepEqual(calls.chunks, [['key', 0, ...idr], ['delta', 1, ...delta], ['delta', 2, ...second]]);
  assert.equal(calls.received, 3);
  assert.equal(calls.drawn, 3);
  assert.equal(calls.closed, 3);
  assert.ok(calls.stopped && calls.signal.aborted);
});

test('a saturated decoder is discarded before backlog accumulates', async t => {
  const calls = fakePlayer(t, 8);
  assert.equal(await stream(() => calls.received++, () => calls.drawn++), false);
  assert.ok(calls.stopped && calls.signal.aborted);
  assert.equal(calls.drawn, 0);
  assert.deepEqual(calls.chunks, []);
});

test('renewal after EOF starts with a new request, decoder and key picture', async t => {
  const calls = fakePlayer(t, 0);
  const read = () => stream(() => calls.received++, () => calls.drawn++);
  assert.equal(await read(), true);
  const first = calls.signal;
  assert.ok(first.aborted && calls.stopped);
  calls.stopped = false;
  assert.equal(await read(), true);
  assert.notEqual(calls.signal, first);
  assert.ok(calls.signal.aborted && calls.stopped);
  assert.deepEqual(calls.chunks[3], ['key', 0, ...idr]);
  assert.equal(calls.closed, 6);
});
