#!/usr/bin/env python3
"""Draws the Gallium logo: a 32x32 pixel-art scene. Standard library only.

Two little monsters (purple = Java, green = Bedrock) talk to each other.
Between their speech bubbles is a double arrow: that is the translator.
They stand on a computer that shows a console.

Run:  python3 logo/generate_logo.py
Makes:
  src/main/resources/assets/gallium/icon.png   (128x128, the mod icon)
  logo/gallium.svg                             (vector version)
"""
import os
import struct
import zlib

N = 32        # the picture is N x N big pixels
SCALE = 4     # 32 * 4 = 128 pixels wide

BG = (0x23, 0x2B, 0x38)       # dark blue-gray
PURPLE = (0x9B, 0x6B, 0xDF)
PURPLE_D = (0x6B, 0x3F, 0xA8)
GREEN = (0x6F, 0xCF, 0x5A)
GREEN_D = (0x3E, 0x8E, 0x3A)
WHITE = (0xF2, 0xF2, 0xF2)
EYE = (0x1A, 0x1A, 0x1F)
CYAN = (0x2F, 0xD6, 0xE0)     # the translator arrows
ORANGE = (0xD9, 0x77, 0x57)   # console prompt
FRAME = (0x8A, 0x94, 0xA6)    # computer case
SCREEN = (0x10, 0x14, 0x1C)   # console background
TEXT = (0x6F, 0xE0, 0x7A)     # console text

px = [[BG] * N for _ in range(N)]


def dot(x, y, c):
    if 0 <= x < N and 0 <= y < N:
        px[y][x] = c


def rect(x, y, w, h, c):
    for yy in range(y, y + h):
        for xx in range(x, x + w):
            dot(xx, yy, c)


def monster(x, color, dark, horns):
    """Body is 8 wide, 8 tall, feet on y=19. x = left edge."""
    rect(x, 12, 8, 6, color)               # body
    rect(x + 1, 11, 6, 1, color)           # rounded top
    rect(x, 17, 8, 1, dark)                # belly shade
    rect(x - 2, 14, 2, 2, color)           # left arm
    rect(x + 8, 14, 2, 2, color)           # right arm
    rect(x + 1, 18, 2, 2, dark)            # left foot
    rect(x + 5, 18, 2, 2, dark)            # right foot
    # eyes: white with a dark pupil
    rect(x + 1, 13, 2, 2, WHITE)
    rect(x + 5, 13, 2, 2, WHITE)
    dot(x + 2, 14, EYE)
    dot(x + 6, 14, EYE)
    # little open mouth (it is talking)
    rect(x + 3, 16, 2, 1, EYE)
    # horns or antenna
    for hx in horns:
        dot(x + hx, 10, dark)
        dot(x + hx, 9, dark)


def bubble(x, y, glyph, tail_right):
    """Speech bubble 9x6 with a tail pointing down to the monster."""
    rect(x, y, 9, 6, WHITE)
    rect(x + 1, y - 1, 7, 1, WHITE)
    rect(x + 1, y + 6, 7, 1, WHITE)
    tx = x + 5 if tail_right else x + 2
    dot(tx, y + 7, WHITE)
    dot(tx, y + 8, WHITE)
    for gx, gy in glyph:
        dot(x + gx, y + gy, EYE)


# --- the two monsters ---------------------------------------------------
monster(4, PURPLE, PURPLE_D, horns=(1, 6))     # purple, two horns
monster(20, GREEN, GREEN_D, horns=(3,))        # green, one antenna
dot(23, 8, GREEN_D)                            # antenna tip
dot(24, 8, GREEN_D)

# --- speech bubbles: different "language" in each -----------------------
# purple says  "Hi"-like strokes, green says dots and dashes
bubble(2, 1, [(2, 1), (2, 2), (2, 3), (3, 2), (4, 1), (4, 2), (4, 3),
              (6, 1), (6, 2), (6, 3)], tail_right=False)
bubble(21, 1, [(1, 2), (2, 2), (4, 2), (6, 2), (7, 2), (3, 1), (3, 3)],
       tail_right=False)

# --- the translator: a double arrow between the bubbles -----------------
rect(13, 3, 6, 1, CYAN)
dot(14, 2, CYAN); dot(15, 1, CYAN)   # right-pointing head is on top row
dot(17, 2, CYAN); dot(16, 1, CYAN)
rect(13, 5, 6, 1, CYAN)
dot(14, 6, CYAN); dot(15, 7, CYAN)
dot(17, 6, CYAN); dot(16, 7, CYAN)

# --- the computer, which they stand on ----------------------------------
rect(3, 20, 26, 9, FRAME)            # monitor case
rect(4, 21, 24, 7, SCREEN)           # screen
rect(13, 29, 6, 1, FRAME)            # neck
rect(9, 30, 14, 1, FRAME)            # base
# console text: prompt ">" in orange, then lines of green text
dot(5, 22, ORANGE); dot(6, 23, ORANGE); dot(5, 24, ORANGE)
rect(8, 23, 1, 1, TEXT)              # blinking cursor "_"
rect(9, 23, 1, 1, TEXT)
rect(12, 22, 7, 1, TEXT)             # output lines
rect(12, 24, 11, 1, TEXT)
rect(12, 26, 5, 1, TEXT)
rect(19, 26, 6, 1, CYAN)             # "translated" line


def write_png(path):
    size = N * SCALE
    raw = bytearray()
    for y in range(size):
        raw.append(0)  # filter type 0 = none
        row = px[y // SCALE]
        for x in range(size):
            raw.extend(row[x // SCALE])

    def chunk(kind, data):
        body = kind + data
        return (struct.pack(">I", len(data)) + body
                + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF))

    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 2, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(bytes(raw), 9))
    png += chunk(b"IEND", b"")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)


def write_svg(path):
    def hexcolor(c):
        return "#%02X%02X%02X" % c

    out = ['<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 %d %d" '
           'width="256" height="256" shape-rendering="crispEdges">' % (N, N),
           '  <rect width="%d" height="%d" fill="%s"/>' % (N, N, hexcolor(BG))]
    for y in range(N):
        for x in range(N):
            if px[y][x] != BG:
                out.append('  <rect x="%d" y="%d" width="1" height="1" fill="%s"/>'
                           % (x, y, hexcolor(px[y][x])))
    out.append("</svg>")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        f.write("\n".join(out) + "\n")


if __name__ == "__main__":
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    write_png(os.path.join(root, "src/main/resources/assets/gallium/icon.png"))
    write_svg(os.path.join(root, "logo/gallium.svg"))
    print("done")
