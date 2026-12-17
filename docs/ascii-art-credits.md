# ASCII-art image picker credits

The built-in image gallery is a hand-curated set of 15 full-colour terminal-art scenes from [ASCII Magic](https://www.ascii-magic.com/ascii), packaged as lossless PNGs for the existing image-only picker/upload flow. The art is selected from the upstream [`ascii-magic-art`](https://github.com/kailashsr38/ascii-magic-art) repository at commit [`b324cb0c60b38cadbf02659b1d3d9d6af2d0a4e1`](https://github.com/kailashsr38/ascii-magic-art/tree/b324cb0c60b38cadbf02659b1d3d9d6af2d0a4e1). The source text glyphs and per-cell palette colours are rendered into a static frame; no raw art is inserted into posts.

Selected works and source modules:

- **Animals:** Butterfly (`butterfly`), Penguin Belly Slide (`penguin-waddle-slide`), Fox Trotting in Snow (`snow-fox-trot`), Sleeping Cat (`sleeping-cat`), Hummingbird at Hibiscus (`hummingbird-hibiscus`).
- **Landscapes:** Arctic Icebergs (`arctic-icebergs`), Mountain Sunrise (`mountain-sunrise`).
- **Cities:** Torii Gate Tunnel (`torii-gate-tunnel`), Venice Gondola Canal (`venice-gondola-canal`), Pagoda Lantern Lane (`kyoto-pagoda-dusk`).
- **Cosmos:** Spiral Galaxy (`spiral-galaxy`), Solar Eclipse (`eclipse`), Meteor Shower Lake (`meteor-shower`).
- **Things:** Clockwork Gears (`clockwork-gears`), Ferris Wheel (`ferris-wheel`).

Each source file is at `https://github.com/kailashsr38/ascii-magic-art/blob/b324cb0c60b38cadbf02659b1d3d9d6af2d0a4e1/pieces/<slug>.js`. The selected pieces are covered by the repository's MIT license. The two files identified as photo-derived exceptions in upstream `NOTICE` (`ocean-sunset.js` and `starry-ridge.js`) are not included. A copy of the upstream MIT license and copyright notice is bundled in the APK at `assets/licenses/ASCII-Magic-MIT.txt`; the generated art images also credit “ASCII Magic · MIT”.

Unicode/kaomoji and locally saved personal artwork remain available. The former low-quality built-in ASCII collection and the prior Interledger-derived samples have been removed.
