# Inter font assets

The phone and TV share a single variable font. Widgets and Replay use the same file through Android XML font resources. Wear OS uses a Latin subset, while web lyrics also include Greek and Cyrillic. Android and the browser handle missing scripts through system fallback.

The source is [Inter from Google Fonts](https://github.com/google/fonts/tree/main/ofl/inter), file `Inter[opsz,wght].ttf` with Git blob ID `047c92f6e2212473dc436020afed689527076d44`. The [SIL Open Font License](../app/src/main/assets/licenses/inter-OFL.txt) ships under `licenses/inter-OFL.txt` on each platform. Keep the license copies in sync with the upstream font when updating.

## Rebuilding

Start at the repository root with the source saved as `build/inter-google.ttf`. The checked-in assets were generated with fontTools 4.67.0 and Brotli 1.2.1. The optical size is fixed at 20 and the weight axis covers Regular through ExtraBold.

```sh
fonttools varLib.instancer build/inter-google.ttf opsz=20 wght=400:800 -o app/src/main/res/font/inter.ttf
fonttools subset app/src/main/res/font/inter.ttf --unicodes="U+0000-024F,U+0300-036F,U+1E00-1EFF,U+2000-206F,U+20A0-20CF,U+2100-214F,U+2190-21FF,U+2212,U+FEFF,U+FFFD" --name-IDs="0,1,2,3,4,5,6,13,14,16,17,25" --no-hinting --output-file=wearos/src/main/res/font/inter.ttf
fonttools subset app/src/main/res/font/inter.ttf --unicodes="U+0000-024F,U+0259,U+02B0-036F,U+0370-03FF,U+0400-052F,U+1E00-1EFF,U+2000-206F,U+20A0-20CF,U+2100-214F,U+2190-21FF,U+2212,U+FEFF,U+FFFD" --name-IDs="0,1,2,3,4,5,6,13,14,16,17,25" --flavor=woff2 --output-file=web/app/src/assets/fonts/inter.woff2
```
