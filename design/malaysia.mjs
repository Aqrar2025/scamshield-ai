// Malaysia's coast from Natural Earth (public domain), without the smallest islands.
import { readFileSync, writeFileSync } from "node:fs";
import { feature } from "topojson-client";
const world = JSON.parse(readFileSync("node_modules/world-atlas/countries-10m.json"));
const land = feature(world, world.objects.countries).features.find((f) => f.properties.name === "Malaysia");
const area = (ring) => Math.abs(ring.reduce((sum, p, i) => { const q = ring[(i + 1) % ring.length]; return sum + p[0] * q[1] - q[0] * p[1]; }, 0) / 2);
writeFileSync("out/malaysia.json", JSON.stringify(land.geometry.coordinates.map((p) => p[0]).filter((r) => area(r) > .01)));
