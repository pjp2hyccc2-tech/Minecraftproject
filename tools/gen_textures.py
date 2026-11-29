#!/usr/bin/env python3
"""
KeibaCraft のテクスチャ (PNG) をすべて作り直す。Pillow と numpy が必要。

    python3 tools/gen_textures.py

生成済みの PNG は src/main/resources/assets/keibacraft/textures に同梱してあるので、
色や模様を変えたいときだけ tools/texgen/ の中を書き換えて実行すればよい。
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from texgen import blocks_items, entities  # noqa: E402
from texgen.common import ROOT  # noqa: E402


def main():
    blocks_items.generate()
    entities.generate()
    count = sum(len(files) for _, _, files in os.walk(ROOT))
    print("ok: %d files in %s" % (count, ROOT))


if __name__ == "__main__":
    main()
