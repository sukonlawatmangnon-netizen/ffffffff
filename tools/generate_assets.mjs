// Generates every binary asset of the "Hero Golem" mod (textures + structure templates).
// Usage:  node tools/generate_assets.mjs     (run from the forge-mod folder)
// No dependencies - only Node.js built-ins.

import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const RES = path.join(ROOT, 'src/main/resources');

function write(rel, buf) {
  const file = path.join(RES, rel);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, buf);
  console.log('wrote', rel, buf.length, 'bytes');
}

/* ------------------------------------------------------------------ */
/*  PNG encoder                                                        */
/* ------------------------------------------------------------------ */
const CRC = (() => {
  const t = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    t[n] = c >>> 0;
  }
  return t;
})();
function crc32(buf) {
  let c = 0xffffffff;
  for (const b of buf) c = CRC[(c ^ b) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}
function chunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length);
  const td = Buffer.concat([Buffer.from(type, 'ascii'), data]);
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(td));
  return Buffer.concat([len, td, crc]);
}
function png(w, h, px) {
  const raw = Buffer.alloc((w * 4 + 1) * h);
  for (let y = 0; y < h; y++) {
    raw[y * (w * 4 + 1)] = 0;
    for (let x = 0; x < w; x++) {
      const o = y * (w * 4 + 1) + 1 + x * 4;
      const p = px[y * w + x];
      raw[o] = p[0];
      raw[o + 1] = p[1];
      raw[o + 2] = p[2];
      raw[o + 3] = p[3] ?? 255;
    }
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0);
  ihdr.writeUInt32BE(h, 4);
  ihdr[8] = 8;
  ihdr[9] = 6;
  return Buffer.concat([
    Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]),
    chunk('IHDR', ihdr),
    chunk('IDAT', zlib.deflateSync(raw, { level: 9 })),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

/* ------------------------------------------------------------------ */
/*  Procedural textures                                                */
/* ------------------------------------------------------------------ */
function hash(x, y, s) {
  let h = (Math.imul(x, 374761393) + Math.imul(y, 668265263) + Math.imul(s, 2147483647)) | 0;
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  h ^= h >>> 16;
  return (h >>> 0) / 4294967296;
}
const mul = (c, f) => c.map((v) => Math.max(0, Math.min(255, Math.round(v * f))));

function golemTexture(ultimate) {
  const W = 128;
  const px = new Array(W * W);
  const stone = ultimate ? [92, 74, 108] : [150, 138, 160];
  const plate = ultimate ? [38, 22, 66] : [56, 38, 92];
  const moss = ultimate ? [90, 120, 40] : [112, 152, 44];
  const crack = ultimate ? [255, 70, 190] : [176, 76, 255];
  for (let y = 0; y < W; y++) {
    for (let x = 0; x < W; x++) {
      const n = 0.55 * hash(x >> 1, y >> 1, 1) + 0.45 * hash(x, y, 2);
      let c = mul(stone, 0.72 + 0.5 * n);
      if (hash(x >> 3, y >> 3, 5) < 0.3) c = mul(plate, 0.8 + 0.5 * n); // dark purple armour plates
      if (hash(x >> 2, y >> 2, 9) < 0.11) c = mul(moss, 0.8 + 0.4 * n); // moss
      if (hash(x, y, 11) > 0.975) c = [232, 142, 30]; // glowing orange spores
      const line = (x * 3 + y * 5 + Math.floor(hash(x >> 3, y >> 3, 13) * 9)) % 23 === 0;
      if (line && hash(x >> 2, y >> 2, 17) > (ultimate ? 0.3 : 0.62)) c = crack; // glowing cracks
      if (ultimate && hash(x >> 1, y >> 1, 21) > 0.93) c = mul(crack, 0.8);
      px[y * W + x] = [...c, 255];
    }
  }
  const set = (x, y, c) => (px[y * W + x] = [...c, 255]);
  // head front face = (8..15, 8..17)
  for (let y = 8; y < 18; y++)
    for (let x = 8; x < 16; x++) set(x, y, mul(stone, 0.85 + 0.25 * hash(x, y, 31)));
  for (let x = 8; x < 16; x++) {
    set(x, 10, [36, 26, 48]);
    set(x, 9, mul(plate, 1.1));
  }
  const eye = ultimate ? [255, 240, 255] : [255, 30, 50];
  for (const [ex, ey] of [[9, 11], [10, 11], [13, 11], [14, 11], [9, 12], [10, 12], [13, 12], [14, 12]]) set(ex, ey, eye);
  for (const [ex, ey] of [[10, 12], [13, 12]]) set(ex, ey, ultimate ? [200, 40, 220] : [120, 0, 20]);
  return png(W, W, px);
}

function armorTexture() {
  const W = 128;
  const px = new Array(W * W);
  for (let y = 0; y < W; y++) {
    for (let x = 0; x < W; x++) {
      const mx = x % 8;
      const my = y % 8;
      if (mx === 0 || my === 0) {
        px[y * W + x] = [0, 0, 0, 0];
        continue;
      }
      let l = 218 + Math.round(hash(x, y, 3) * 22);
      if (mx === 1 || my === 1) l += 14;
      if (mx === 7 || my === 7) l -= 38;
      if (mx === 4 && my === 4) l -= 70;
      l = Math.max(0, Math.min(255, l));
      px[y * W + x] = [l, l, l, 255];
    }
  }
  return png(W, W, px);
}

function itemTexture(draw) {
  const px = new Array(256).fill(null).map(() => [0, 0, 0, 0]);
  const set = (x, y, c) => {
    if (x >= 0 && x < 16 && y >= 0 && y < 16) px[y * 16 + x] = [...c, 255];
  };
  draw(set);
  return png(16, 16, px);
}

const swordTex = itemTexture((set) => {
  for (let i = 0; i < 9; i++) {
    set(6 + i, 9 - i, [96, 40, 168]);
    set(7 + i, 9 - i, [176, 96, 255]);
    set(5 + i, 9 - i, [42, 16, 84]);
  }
  set(15, 0, [210, 150, 255]);
  for (let i = 0; i < 5; i++) set(3 + i, 8 + i, [64, 62, 74]); // guard
  set(2, 7, [40, 38, 48]);
  set(8, 13, [40, 38, 48]);
  set(4, 11, [74, 44, 34]);
  set(3, 12, [74, 44, 34]);
  set(2, 13, [62, 36, 28]);
  set(1, 14, [150, 120, 40]);
  set(2, 14, [110, 86, 30]);
});

const orbTex = itemTexture((set) => {
  for (let y = 0; y < 16; y++)
    for (let x = 0; x < 16; x++) {
      const d = Math.hypot(x - 7.5, y - 7.5);
      if (d <= 6.2) {
        const t = d / 6.2;
        const c = [Math.round(70 + 150 * (1 - t)), Math.round(20 + 70 * (1 - t)), Math.round(150 + 105 * (1 - t))];
        set(x, y, c);
      } else if (d <= 7.4) set(x, y, [40, 10, 90]);
    }
  set(5, 5, [255, 255, 255]);
  set(6, 5, [235, 220, 255]);
  set(5, 6, [235, 220, 255]);
  set(10, 10, [255, 90, 200]);
});

write('assets/hero_golem/textures/entity/hero_golem.png', golemTexture(false));
write('assets/hero_golem/textures/entity/hero_golem_ultimate.png', golemTexture(true));
write('assets/hero_golem/textures/entity/hero_golem_armor.png', armorTexture());
write('assets/hero_golem/textures/item/hero_sword.png', swordTex);
write('assets/hero_golem/textures/item/soul_orb.png', orbTex);

/* ------------------------------------------------------------------ */
/*  NBT writer (gzip, big endian)                                      */
/* ------------------------------------------------------------------ */
const nb = {
  byte: (v) => ({ t: 1, v }),
  short: (v) => ({ t: 2, v }),
  int: (v) => ({ t: 3, v }),
  float: (v) => ({ t: 5, v }),
  double: (v) => ({ t: 6, v }),
  string: (v) => ({ t: 8, v }),
  list: (type, v) => ({ t: 9, type, v }),
  compound: (v) => ({ t: 10, v }),
};
const wStr = (s) => {
  const b = Buffer.from(s, 'utf8');
  const h = Buffer.alloc(2);
  h.writeUInt16BE(b.length);
  return Buffer.concat([h, b]);
};
function payload(tag) {
  switch (tag.t) {
    case 1:
      return Buffer.from([tag.v & 0xff]);
    case 2: {
      const b = Buffer.alloc(2);
      b.writeInt16BE(tag.v);
      return b;
    }
    case 3: {
      const b = Buffer.alloc(4);
      b.writeInt32BE(tag.v);
      return b;
    }
    case 5: {
      const b = Buffer.alloc(4);
      b.writeFloatBE(tag.v);
      return b;
    }
    case 6: {
      const b = Buffer.alloc(8);
      b.writeDoubleBE(tag.v);
      return b;
    }
    case 8:
      return wStr(tag.v);
    case 9: {
      const head = Buffer.alloc(5);
      head.writeUInt8(tag.v.length ? tag.type : 0, 0);
      head.writeInt32BE(tag.v.length, 1);
      return Buffer.concat([head, ...tag.v.map(payload)]);
    }
    case 10: {
      const parts = [];
      for (const [k, val] of Object.entries(tag.v)) parts.push(Buffer.from([val.t]), wStr(k), payload(val));
      parts.push(Buffer.from([0]));
      return Buffer.concat(parts);
    }
    default:
      throw new Error('bad tag ' + tag.t);
  }
}
const writeNbt = (root) => zlib.gzipSync(Buffer.concat([Buffer.from([10]), wStr(''), payload(root)]));

/* ------------------------------------------------------------------ */
/*  Structure template builder                                         */
/* ------------------------------------------------------------------ */
class Tpl {
  constructor(w, h, d) {
    this.size = [w, h, d];
    this.cells = new Map();
    this.entities = [];
  }
  set(x, y, z, name, props = null, nbt = null) {
    if (x < 0 || y < 0 || z < 0 || x >= this.size[0] || y >= this.size[1] || z >= this.size[2])
      throw new Error(`out of bounds ${x},${y},${z} (${name})`);
    this.cells.set(`${x},${y},${z}`, { name, props, nbt });
  }
  fill(x1, y1, z1, x2, y2, z2, name, props = null) {
    for (let x = x1; x <= x2; x++)
      for (let y = y1; y <= y2; y++) for (let z = z1; z <= z2; z++) this.set(x, y, z, name, props);
  }
  toBuffer() {
    const palette = [];
    const index = new Map();
    const blocks = [];
    for (const [key, c] of this.cells) {
      const pk = c.name + JSON.stringify(c.props || {});
      if (!index.has(pk)) {
        index.set(pk, palette.length);
        const entry = { Name: nb.string(c.name) };
        if (c.props) {
          const o = {};
          for (const [k, v] of Object.entries(c.props)) o[k] = nb.string(String(v));
          entry.Properties = nb.compound(o);
        }
        palette.push(nb.compound(entry));
      }
      const [x, y, z] = key.split(',').map(Number);
      const b = {
        pos: nb.list(3, [nb.int(x), nb.int(y), nb.int(z)]),
        state: nb.int(index.get(pk)),
      };
      if (c.nbt) b.nbt = c.nbt;
      blocks.push(nb.compound(b));
    }
    return writeNbt(
      nb.compound({
        size: nb.list(3, this.size.map(nb.int)),
        entities: nb.list(10, this.entities),
        blocks: nb.list(10, blocks),
        palette: nb.list(10, palette),
        DataVersion: nb.int(3465),
      }),
    );
  }
}

const AIR = 'minecraft:air';
const SB = 'minecraft:stone_bricks';
const CSB = 'minecraft:cracked_stone_bricks';
const MSB = 'minecraft:mossy_stone_bricks';
const CHSB = 'minecraft:chiseled_stone_bricks';

const chestNbt = (loot) => nb.compound({ id: nb.string('minecraft:chest'), LootTable: nb.string(loot) });
const spawnerNbt = (entityId) =>
  nb.compound({
    id: nb.string('minecraft:mob_spawner'),
    SpawnData: nb.compound({ entity: nb.compound({ id: nb.string(entityId) }) }),
    SpawnPotentials: nb.list(10, [
      nb.compound({
        data: nb.compound({ entity: nb.compound({ id: nb.string(entityId) }) }),
        weight: nb.int(1),
      }),
    ]),
    Delay: nb.short(20),
    MinSpawnDelay: nb.short(150),
    MaxSpawnDelay: nb.short(450),
    SpawnCount: nb.short(4),
    MaxNearbyEntities: nb.short(9),
    RequiredPlayerRange: nb.short(16),
    SpawnRange: nb.short(4),
  });

const brick = (x, z, mossyBias = 0) => {
  const h = hash(x, z, 77);
  if (h < 0.12 + mossyBias) return MSB;
  if (h > 0.86) return CSB;
  return SB;
};

/* ------------------------------------------------------------------ */
/*  1) Village cave entrance + sleeping chamber of the Hero            */
/*     size 13 x 17 x 21. Floor level of the village = y 9.            */
/*     Jigsaw sits at (6, 9, 20) facing south (towards the street).    */
/* ------------------------------------------------------------------ */
{
  const t = new Tpl(13, 17, 21);

  // chamber shell + interior
  for (let x = 0; x <= 12; x++)
    for (let y = 0; y <= 7; y++)
      for (let z = 0; z <= 10; z++) t.set(x, y, z, y === 0 ? brick(x, z, 0.1) : SB);
  t.fill(1, 1, 1, 11, 6, 9, AIR);

  // pedestal (golem stands on y=2)
  t.fill(5, 1, 2, 7, 1, 4, CHSB);
  // corner pillars + soul lanterns
  for (const [px, pz] of [[2, 2], [10, 2], [2, 8], [10, 8]]) {
    for (let y = 1; y <= 5; y++) t.set(px, y, pz, CHSB);
    t.set(px, 6, pz, 'minecraft:soul_lantern', { hanging: 'false', waterlogged: 'false' });
  }
  t.set(6, 6, 6, 'minecraft:lantern', { hanging: 'true', waterlogged: 'false' });
  t.set(3, 6, 5, 'minecraft:lantern', { hanging: 'true', waterlogged: 'false' });
  t.set(9, 6, 5, 'minecraft:lantern', { hanging: 'true', waterlogged: 'false' });
  // crying obsidian "heart" behind the hero
  t.set(6, 5, 1, 'minecraft:crying_obsidian');
  t.set(5, 5, 1, 'minecraft:crying_obsidian');
  t.set(7, 5, 1, 'minecraft:crying_obsidian');
  // chest with supplies + map to the secret sanctum
  t.set(1, 1, 5, 'minecraft:chest', { facing: 'east', type: 'single', waterlogged: 'false' }, chestNbt('hero_golem:chests/hero_cave'));

  // stairwell (k = 0..8 going down towards -z)
  for (let k = 0; k <= 8; k++) {
    const z = 16 - k;
    const ys = 9 - k;
    if (z >= 11) {
      for (let x = 4; x <= 8; x++) for (let y = ys; y <= ys + 4; y++) t.set(x, y, z, SB);
    }
    if (z === 10) for (let x = 4; x <= 8; x++) for (let y = ys; y <= ys + 4; y++) if (y <= 6) t.set(x, y, z, SB);
    for (let x = 5; x <= 7; x++) for (let y = ys + 1; y <= ys + 3; y++) t.set(x, y, z, AIR);
    for (let x = 5; x <= 7; x++) {
      for (let y = 0; y < ys; y++) t.set(x, y, z, SB);
      t.set(x, ys, z, 'minecraft:stone_brick_stairs', { facing: 'south', half: 'bottom', shape: 'straight', waterlogged: 'false' });
    }
  }

  // surface plaza + visible gate
  for (let x = 2; x <= 10; x++)
    for (let z = 14; z <= 20; z++) {
      const inTunnel = x >= 5 && x <= 7 && z <= 16;
      if (!inTunnel) t.set(x, 9, z, brick(x, z, 0.08));
    }
  for (const [px, pz] of [[3, 17], [9, 17], [3, 19], [9, 19]]) {
    for (let y = 10; y <= 14; y++) t.set(px, y, pz, y === 10 || y === 14 ? CHSB : SB);
    t.set(px, 15, pz, SB);
    t.set(px, 16, pz, 'minecraft:crying_obsidian');
  }
  for (let x = 4; x <= 8; x++) {
    t.set(x, 15, 17, SB);
    t.set(x, 15, 19, SB);
  }
  for (const px of [3, 9]) t.set(px, 15, 18, SB);
  t.set(4, 14, 17, 'minecraft:soul_lantern', { hanging: 'true', waterlogged: 'false' });
  t.set(8, 14, 17, 'minecraft:soul_lantern', { hanging: 'true', waterlogged: 'false' });
  t.set(4, 14, 19, 'minecraft:lantern', { hanging: 'true', waterlogged: 'false' });
  t.set(8, 14, 19, 'minecraft:lantern', { hanging: 'true', waterlogged: 'false' });

  // jigsaw: village street connection
  t.set(6, 9, 20, 'minecraft:jigsaw', { orientation: 'south_up' }, nb.compound({
    id: nb.string('minecraft:jigsaw'),
    name: nb.string('minecraft:building_entrance'),
    target: nb.string('minecraft:empty'),
    pool: nb.string('minecraft:empty'),
    joint: nb.string('rollable'),
    final_state: nb.string('minecraft:stone_bricks'),
  }));

  // the sleeping Hero
  t.entities.push(
    nb.compound({
      pos: nb.list(6, [nb.double(6.5), nb.double(2.0), nb.double(3.5)]),
      blockPos: nb.list(3, [nb.int(6), nb.int(2), nb.int(3)]),
      nbt: nb.compound({
        id: nb.string('hero_golem:hero_golem'),
        Rotation: nb.list(5, [nb.float(0), nb.float(0)]),
        PersistenceRequired: nb.byte(1),
        NoAI: nb.byte(1),
      }),
    }),
  );

  write('data/hero_golem/structures/village/hero_cave_entrance.nbt', t.toBuffer());
}

/* ------------------------------------------------------------------ */
/*  2) Secret sanctum (sealed underground dungeon)                     */
/*     size 19 x 8 x 31                                                */
/* ------------------------------------------------------------------ */
{
  const DB = 'minecraft:deepslate_bricks';
  const t = new Tpl(19, 8, 31);
  for (let x = 0; x < 19; x++)
    for (let y = 0; y < 8; y++)
      for (let z = 0; z < 31; z++) {
        const h = hash(x, y * 31 + z, 5);
        t.set(x, y, z, h < 0.12 ? 'minecraft:cracked_deepslate_bricks' : h > 0.9 ? 'minecraft:deepslate_tiles' : DB);
      }
  const carve = (x1, y1, z1, x2, y2, z2) => t.fill(x1, y1, z1, x2, y2, z2, AIR);
  carve(2, 1, 1, 16, 5, 9); // hall 1
  carve(8, 1, 10, 10, 3, 13); // corridor 1
  carve(2, 1, 14, 16, 5, 22); // hall 2
  carve(8, 1, 23, 10, 3, 25); // corridor 2
  carve(4, 1, 26, 14, 5, 29); // inner sanctum

  const lantern = (x, y, z) => t.set(x, y, z, 'minecraft:soul_lantern', { hanging: 'true', waterlogged: 'false' });
  // pillars in the halls
  for (const [z1, z2] of [[2, 8], [15, 21]])
    for (const x of [3, 15])
      for (const z of [z1, z2]) {
        for (let y = 1; y <= 5; y++) t.set(x, y, z, 'minecraft:chiseled_deepslate');
      }
  lantern(9, 5, 5);
  lantern(5, 5, 18);
  lantern(13, 5, 18);
  lantern(9, 5, 27);
  // spawners (ordinary monsters)
  t.set(9, 1, 5, 'minecraft:spawner', null, spawnerNbt('minecraft:zombie'));
  t.set(6, 1, 18, 'minecraft:spawner', null, spawnerNbt('minecraft:skeleton'));
  t.set(12, 1, 18, 'minecraft:spawner', null, spawnerNbt('minecraft:spider'));
  // altar with the Soul Orb
  t.fill(8, 1, 28, 10, 1, 28, 'minecraft:crying_obsidian');
  t.set(9, 2, 28, 'minecraft:chest', { facing: 'north', type: 'single', waterlogged: 'false' }, chestNbt('hero_golem:chests/hero_sanctum'));
  t.set(8, 2, 28, 'minecraft:soul_lantern', { hanging: 'false', waterlogged: 'false' });
  t.set(10, 2, 28, 'minecraft:soul_lantern', { hanging: 'false', waterlogged: 'false' });
  write('data/hero_golem/structures/hero_sanctum.nbt', t.toBuffer());
}
