import test from 'node:test';
import assert from 'node:assert/strict';
import { inspectCustomEmojiImage } from '../src/custom-emojis.js';

function png(width=64,height=64) {
  const b=Buffer.alloc(24);
  Buffer.from([137,80,78,71,13,10,26,10]).copy(b,0);
  b.writeUInt32BE(width,16); b.writeUInt32BE(height,20);
  return 'data:image/png;base64,'+b.toString('base64');
}
test('accepts a bounded PNG image with valid signature and dimensions',()=>{
  const result=inspectCustomEmojiImage(png());
  assert.equal(result.mimeType,'image/png');
  assert.equal(result.bytes.length,24);
});
test('rejects SVG, malformed base64 and oversized dimensions',()=>{
  assert.equal(inspectCustomEmojiImage('data:image/svg+xml;base64,PHN2Zz4=').error,'UNSUPPORTED_EMOJI_FORMAT');
  assert.equal(inspectCustomEmojiImage('data:image/png;base64,!!!').error,'UNSUPPORTED_EMOJI_FORMAT');
  assert.equal(inspectCustomEmojiImage(png(129,64)).error,'INVALID_EMOJI_DIMENSIONS');
});
test('rejects content whose signature does not match the declared image type',()=>{
  const fake=Buffer.alloc(24).toString('base64');
  assert.equal(inspectCustomEmojiImage('data:image/png;base64,'+fake).error,'INVALID_EMOJI_IMAGE');
});
