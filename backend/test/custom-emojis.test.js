import test from 'node:test';
import assert from 'node:assert/strict';
import { inspectCustomEmojiImage } from '../src/custom-emojis.js';

const VALID_PNG='data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR4nGP4z8DwHwAFAAH/iZk9HQAAAABJRU5ErkJggg==';
function data(bytes){return 'data:image/png;base64,'+bytes.toString('base64');}

test('accepts a fully structured PNG with valid CRC and decodable pixel data',()=>{
  const result=inspectCustomEmojiImage(VALID_PNG);
  assert.equal(result.mimeType,'image/png');
  assert.equal(result.width,1);
  assert.equal(result.height,1);
});

test('rejects a PNG header-only payload that previously passed shallow checks',()=>{
  const b=Buffer.alloc(24);
  Buffer.from([137,80,78,71,13,10,26,10]).copy(b);
  b.writeUInt32BE(1,16);b.writeUInt32BE(1,20);
  assert.equal(inspectCustomEmojiImage(data(b)).error,'INVALID_EMOJI_IMAGE');
});

test('rejects SVG, malformed base64 and oversized dimensions',()=>{
  assert.equal(inspectCustomEmojiImage('data:image/svg+xml;base64,PHN2Zz4=').error,'UNSUPPORTED_EMOJI_FORMAT');
  assert.equal(inspectCustomEmojiImage('data:image/png;base64,!!!').error,'UNSUPPORTED_EMOJI_FORMAT');
  const b=Buffer.from(VALID_PNG.split(',')[1],'base64');
  b.writeUInt32BE(129,16);
  assert.equal(inspectCustomEmojiImage(data(b)).error,'INVALID_EMOJI_IMAGE');
});

test('rejects a corrupt PNG CRC and trailing data',()=>{
  const b=Buffer.from(VALID_PNG.split(',')[1],'base64');
  b[29]^=0xff;
  assert.equal(inspectCustomEmojiImage(data(b)).error,'INVALID_EMOJI_IMAGE');
  assert.equal(inspectCustomEmojiImage(data(Buffer.concat([Buffer.from(VALID_PNG.split(',')[1],'base64'),Buffer.from([0])]))).error,'INVALID_EMOJI_IMAGE');
});

test('rejects WebP until a full image decoder is enabled on the server',()=>{
  assert.equal(inspectCustomEmojiImage('data:image/webp;base64,UklGRg==').error,'UNSUPPORTED_EMOJI_FORMAT');
});
