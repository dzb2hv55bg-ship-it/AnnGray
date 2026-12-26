import test from 'node:test';
import assert from 'node:assert/strict';
import { inspectCustomEmojiImage } from '../src/custom-emojis.js';

const VALID_PNG='data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR4nGP4z8DwHwAFAAH/iZk9HQAAAABJRU5ErkJggg==';
function data(bytes){return 'data:image/png;base64,'+bytes.toString('base64');}

function webp({animated=false,includeFrame=true}={}) {
  const chunks=[];
  const chunk=(type,payload)=>{
    const header=Buffer.alloc(8);header.write(type,0,'ascii');header.writeUInt32LE(payload.length,4);
    chunks.push(header,payload);
    if(payload.length&1) chunks.push(Buffer.from([0]));
  };
  const vp8x=Buffer.alloc(10);vp8x[0]=animated?0x02:0;
  chunk('VP8X',vp8x);
  if(animated) chunk('ANIM',Buffer.alloc(6));
  if(includeFrame) {
    const vp8l=Buffer.alloc(5);vp8l[0]=0x2f;
    vp8l.writeUInt32LE(0,1); // 1x1 lossless frame
    chunk('VP8L',vp8l);
  }
  const body=Buffer.concat([Buffer.from('WEBP'),...chunks]);
  const riff=Buffer.alloc(8);riff.write('RIFF',0,'ascii');riff.writeUInt32LE(body.length,4);
  return Buffer.concat([riff,body]);
}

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

test('accepts a static WebP with an actual VP8L frame',()=>{
  const result=inspectCustomEmojiImage('data:image/webp;base64,'+webp().toString('base64'));
  assert.equal(result.mimeType,'image/webp');
  assert.equal(result.width,1);
  assert.equal(result.height,1);
});

test('rejects animated WebP and extended WebP without an image frame',()=>{
  assert.equal(inspectCustomEmojiImage('data:image/webp;base64,'+webp({animated:true}).toString('base64')).error,'INVALID_EMOJI_IMAGE');
  assert.equal(inspectCustomEmojiImage('data:image/webp;base64,'+webp({includeFrame:false}).toString('base64')).error,'INVALID_EMOJI_IMAGE');
});
