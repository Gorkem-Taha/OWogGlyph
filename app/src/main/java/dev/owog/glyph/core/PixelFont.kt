package dev.owog.glyph.core

/**
 * Compact, crisp bitmap fonts (3x5 micro & 5x7 standard) designed specifically
 * for the 25x25 Nothing Phone (3) Glyph Matrix so text stays small, sharp, and legible.
 * Supports uppercase ASCII, digits, common symbols, and Turkish letters.
 */
enum class PixelFontSize(val charWidth: Int, val charHeight: Int, val spacing: Int) {
    MICRO_3X5(3, 5, 1),
    CRISP_5X7(5, 7, 1),
}

object PixelFont {
    const val MAX_TEXT_LENGTH = 40

    private val glyphs3x5: Map<Char, List<String>> = mapOf(
        'A' to listOf(".#.", "#.#", "###", "#.#", "#.#"),
        'B' to listOf("##.", "#.#", "##.", "#.#", "##."),
        'C' to listOf(".##", "#..", "#..", "#..", ".##"),
        'Ç' to listOf(".##", "#..", "#..", ".##", "..#"),
        'D' to listOf("##.", "#.#", "#.#", "#.#", "##."),
        'E' to listOf("###", "#..", "##.", "#..", "###"),
        'F' to listOf("###", "#..", "##.", "#..", "#.."),
        'G' to listOf(".##", "#..", "#.#", "#.#", ".##"),
        'Ğ' to listOf("###", ".##", "#..", "#.#", ".##"),
        'H' to listOf("#.#", "#.#", "###", "#.#", "#.#"),
        'I' to listOf("###", ".#.", ".#.", ".#.", "###"),
        'İ' to listOf(".#.", "...", ".#.", ".#.", ".#."),
        'J' to listOf("..#", "..#", "..#", "#.#", ".#."),
        'K' to listOf("#.#", "#.#", "##.", "#.#", "#.#"),
        'L' to listOf("#..", "#..", "#..", "#..", "###"),
        'M' to listOf("#.#", "###", "###", "#.#", "#.#"),
        'N' to listOf("###", "#.#", "#.#", "#.#", "#.#"),
        'O' to listOf(".#.", "#.#", "#.#", "#.#", ".#."),
        'Ö' to listOf("#.#", ".#.", "#.#", "#.#", ".#."),
        'P' to listOf("##.", "#.#", "##.", "#..", "#.."),
        'Q' to listOf(".#.", "#.#", "#.#", ".##", "..#"),
        'R' to listOf("##.", "#.#", "##.", "#.#", "#.#"),
        'S' to listOf(".##", "#..", ".#.", "..#", "##."),
        'Ş' to listOf(".##", "#..", ".#.", "##.", ".#."),
        'T' to listOf("###", ".#.", ".#.", ".#.", ".#."),
        'U' to listOf("#.#", "#.#", "#.#", "#.#", "###"),
        'Ü' to listOf("#.#", "...", "#.#", "#.#", "###"),
        'V' to listOf("#.#", "#.#", "#.#", "#.#", ".#."),
        'W' to listOf("#.#", "#.#", "###", "###", "#.#"),
        'X' to listOf("#.#", "#.#", ".#.", "#.#", "#.#"),
        'Y' to listOf("#.#", "#.#", ".#.", ".#.", ".#."),
        'Z' to listOf("###", "..#", ".#.", "#..", "###"),
        '0' to listOf("###", "#.#", "#.#", "#.#", "###"),
        '1' to listOf(".#.", "##.", ".#.", ".#.", "###"),
        '2' to listOf("###", "..#", "###", "#..", "###"),
        '3' to listOf("###", "..#", ".##", "..#", "###"),
        '4' to listOf("#.#", "#.#", "###", "..#", "..#"),
        '5' to listOf("###", "#..", "###", "..#", "###"),
        '6' to listOf("###", "#..", "###", "#.#", "###"),
        '7' to listOf("###", "..#", "..#", ".#.", ".#."),
        '8' to listOf("###", "#.#", "###", "#.#", "###"),
        '9' to listOf("###", "#.#", "###", "..#", "###"),
        ':' to listOf("...", ".#.", "...", ".#.", "..."),
        '.' to listOf("...", "...", "...", "...", ".#."),
        '!' to listOf(".#.", ".#.", ".#.", "...", ".#."),
        '?' to listOf("##.", "..#", ".#.", "...", ".#."),
        '-' to listOf("...", "...", "###", "...", "..."),
        '+' to listOf("...", ".#.", "###", ".#.", "..."),
        '/' to listOf("..#", "..#", ".#.", "#..", "#.."),
        '%' to listOf("#.#", "..#", ".#.", "#..", "#.#"),
        '<' to listOf("..#", ".#.", "#..", ".#.", "..#"),
        '>' to listOf("#..", ".#.", "..#", ".#.", "#.."),
        ' ' to listOf("...", "...", "...", "...", "..."),
    )

    private val glyphs5x7: Map<Char, List<String>> = mapOf(
        'A' to listOf(".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
        'B' to listOf("####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."),
        'C' to listOf(".####", "#....", "#....", "#....", "#....", "#....", ".####"),
        'Ç' to listOf(".####", "#....", "#....", "#....", ".####", "..#..", ".#..."),
        'D' to listOf("####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."),
        'E' to listOf("#####", "#....", "#....", "####.", "#....", "#....", "#####"),
        'F' to listOf("#####", "#....", "#....", "####.", "#....", "#....", "#...."),
        'G' to listOf(".####", "#....", "#....", "#..##", "#...#", "#...#", ".####"),
        'Ğ' to listOf(".###.", ".....", ".####", "#....", "#..##", "#...#", ".####"),
        'H' to listOf("#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
        'I' to listOf(".###.", "..#..", "..#..", "..#..", "..#..", "..#..", ".###."),
        'İ' to listOf("..#..", ".....", ".###.", "..#..", "..#..", "..#..", ".###."),
        'J' to listOf("..###", "...#.", "...#.", "...#.", "#..#.", "#..#.", ".##.."),
        'K' to listOf("#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"),
        'L' to listOf("#....", "#....", "#....", "#....", "#....", "#....", "#####"),
        'M' to listOf("#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"),
        'N' to listOf("#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#", "#...#"),
        'O' to listOf(".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
        'Ö' to listOf(".#.#.", ".....", ".###.", "#...#", "#...#", "#...#", ".###."),
        'P' to listOf("####.", "#...#", "#...#", "####.", "#....", "#....", "#...."),
        'Q' to listOf(".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"),
        'R' to listOf("####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"),
        'S' to listOf(".####", "#....", "#....", ".###.", "....#", "....#", "####."),
        'Ş' to listOf(".####", "#....", ".###.", "....#", "####.", "..#..", ".#..."),
        'T' to listOf("#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."),
        'U' to listOf("#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
        'Ü' to listOf(".#.#.", ".....", "#...#", "#...#", "#...#", "#...#", ".###."),
        'V' to listOf("#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#.."),
        'W' to listOf("#...#", "#...#", "#...#", "#.#.#", "#.#.#", "##.##", "#...#"),
        'X' to listOf("#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"),
        'Y' to listOf("#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."),
        'Z' to listOf("#####", "....#", "...#.", "..#..", ".#...", "#....", "#####"),
        '0' to listOf(".###.", "#..##", "#.#.#", "#.#.#", "##..#", "#...#", ".###."),
        '1' to listOf("..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."),
        '2' to listOf(".###.", "#...#", "....#", "..##.", ".#...", "#....", "#####"),
        '3' to listOf("####.", "....#", "....#", ".###.", "....#", "....#", "####."),
        '4' to listOf("#...#", "#...#", "#...#", "#####", "....#", "....#", "....#"),
        '5' to listOf("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
        '6' to listOf(".###.", "#....", "####.", "#...#", "#...#", "#...#", ".###."),
        '7' to listOf("#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."),
        '8' to listOf(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
        '9' to listOf(".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."),
        ':' to listOf(".....", "..#..", "..#..", ".....", "..#..", "..#..", "....."),
        '.' to listOf(".....", ".....", ".....", ".....", ".....", "..#..", "..#.."),
        '!' to listOf("..#..", "..#..", "..#..", "..#..", "..#..", ".....", "..#.."),
        '-' to listOf(".....", ".....", ".....", "#####", ".....", ".....", "....."),
        '+' to listOf(".....", "..#..", "..#..", "#####", "..#..", "..#..", "....."),
        ' ' to listOf(".....", ".....", ".....", ".....", ".....", ".....", "....."),
    )

    private fun normalizeChar(ch: Char): Char = when (ch) {
        'i' -> 'İ'
        'ı' -> 'I'
        'ç' -> 'Ç'
        'ğ' -> 'Ğ'
        'ö' -> 'Ö'
        'ş' -> 'Ş'
        'ü' -> 'Ü'
        else -> ch.uppercaseChar()
    }

    fun glyphFor(ch: Char, size: PixelFontSize): List<String> {
        val norm = normalizeChar(ch)
        return when (size) {
            PixelFontSize.MICRO_3X5 -> glyphs3x5[norm] ?: glyphs3x5[' ']!!
            PixelFontSize.CRISP_5X7 -> glyphs5x7[norm] ?: glyphs5x7[' ']!!
        }
    }

    fun measureWidth(text: String, size: PixelFontSize): Int {
        if (text.isEmpty()) return 0
        return text.length * size.charWidth + (text.length - 1) * size.spacing
    }

    /** Draws text onto a [CanvasBuilder] at top-left ([startX], [startY]). */
    fun drawText(
        canvas: CanvasBuilder,
        text: String,
        startX: Int,
        startY: Int,
        size: PixelFontSize = PixelFontSize.MICRO_3X5,
        brightness: Int = 255,
    ) {
        var cursorX = startX
        for (ch in text) {
            val rows = glyphFor(ch, size)
            for (ry in rows.indices) {
                val row = rows[ry]
                for (rx in row.indices) {
                    if (row[rx] == '#') {
                        canvas.blendMax(cursorX + rx, startY + ry, brightness)
                    }
                }
            }
            cursorX += size.charWidth + size.spacing
        }
    }

    /**
     * Generates a compact, sharp animation for [text].
     * - If the text fits inside the circular center width, produces a clean centered frame
     *   (or gently breathing 2-frame loop).
     * - Otherwise generates smooth pixel-by-pixel horizontal marquee frames.
     */
    fun buildTextAnimation(
        id: String,
        name: String,
        text: String,
        size: PixelFontSize = PixelFontSize.MICRO_3X5,
        brightness: Int = 235,
        frameDurationMs: Int = 95,
        withSubtleBorder: Boolean = true,
    ): GlyphAnimation {
        val clean = text.trim().take(MAX_TEXT_LENGTH).ifEmpty { "OWOG" }
        val textWidth = measureWidth(clean, size)
        val y = (MatrixGeometry.SIZE - size.charHeight) / 2
        val safeStaticWidth = 19

        val frames = if (textWidth <= safeStaticWidth) {
            val x = (MatrixGeometry.SIZE - textWidth) / 2
            listOf(
                CanvasBuilder().apply {
                    if (withSubtleBorder) circleRing(12.0, 12.0, 11.8, 0.55, 55)
                    drawText(this, clean, x, y, size, brightness)
                }.buildFrame(650),
                CanvasBuilder().apply {
                    if (withSubtleBorder) circleRing(12.0, 12.0, 11.8, 0.55, 95)
                    drawText(this, clean, x, y, size, brightness)
                }.buildFrame(650),
            )
        } else {
            val startOffset = MatrixGeometry.SIZE - 2
            val endOffset = -textWidth + 2
            val list = mutableListOf<GlyphFrame>()
            var x = startOffset
            while (x >= endOffset) {
                list += CanvasBuilder().apply {
                    if (withSubtleBorder) {
                        for (px in 6..18) {
                            blendMax(px, 3, 45)
                            blendMax(px, 21, 45)
                        }
                    }
                    drawText(this, clean, x, y, size, brightness)
                }.buildFrame(frameDurationMs)
                x -= 1
            }
            list
        }

        return GlyphAnimation(
            id = id,
            name = name,
            description = "Compact ${size.charWidth}x${size.charHeight} pixel text: \"$clean\"",
            category = "Text",
            frames = frames,
            loop = true,
            builtIn = false,
        ).normalized()
    }
}
