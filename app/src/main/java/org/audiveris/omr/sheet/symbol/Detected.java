//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                        D e t e c t e d                                         //
//                                                                                                //
//------------------------------------------------------------------------------------------------//
// musicPDF: the app's trained symbol detector, read where the classifier reads a glyph.
//------------------------------------------------------------------------------------------------//
package org.audiveris.omr.sheet.symbol;

import org.audiveris.omr.classifier.Evaluation;
import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.ui.symbol.BravuraSymbols;

import java.awt.Rectangle;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The symbols the app's detector found on a page, when the app gives them: the folder named
 * by the environment variable MUSICPDF_DETECTED holds {@code sheet-N.tsv}, one symbol a line,
 * {@code x0 y0 x1 y1 code score}, in the sheet image's pixels, {@code code} the symbol's SMuFL
 * code point.
 * <p>
 * Where a glyph is one of those symbols (they cover each other), the detector's reading comes
 * first, with its score as grade. Where the classifier names a kind of symbol the detector
 * knows and the detector saw no such symbol on that ink (the bottom of a tuplet's 3, the end of
 * a ledger line beside a head: read as a dot), that reading keeps only a third of its grade;
 * so does a dot where the detector saw none (no augmentation dot, staccato, repeat dot or
 * fermata on that ink).
 */
public final class Detected
{
    /** The kinds of symbol taken from the detector: the marks set on and beside notes. */
    private static final Set<Shape> KINDS = EnumSet.of(
            Shape.AUGMENTATION_DOT,
            Shape.STACCATO,
            Shape.STACCATISSIMO,
            Shape.TENUTO,
            Shape.ACCENT,
            Shape.STRONG_ACCENT,
            Shape.TUPLET_THREE,
            Shape.TUPLET_SIX,
            Shape.FLAT,
            Shape.NATURAL,
            Shape.SHARP,
            Shape.DOUBLE_FLAT,
            Shape.DOUBLE_SHARP,
            Shape.QUARTER_REST,
            Shape.EIGHTH_REST,
            Shape.ONE_16TH_REST,
            Shape.ONE_32ND_REST);

    /** The detector's symbols that hold a dot: augmentation dot, staccato, repeat dot, fermata. */
    private static final Set<Integer> DOTS = Set.of(0xE1E7, 0xE4A2, 0xE043, 0xE4C0);

    private static final double SURE = 0.5;

    private static final double COVER = 0.6;

    /** What is left of the grade of a mark the detector did not see (MUSICPDF_UNSEEN; 0: dropped). */
    private static final double UNSEEN = unseen();

    private static double unseen ()
    {
        try {
            return Double.parseDouble(System.getenv().getOrDefault("MUSICPDF_UNSEEN", "0.3333"));
        } catch (NumberFormatException ex) {
            return 1.0 / 3;
        }
    }

    private static final Map<Integer, List<double[]>> pages = new HashMap<>();

    private static Map<Integer, Shape> byCode;

    private Detected ()
    {
    }

    /**
     * The classifier's evaluations of a glyph, the detector's reading taken in.
     */
    public static Evaluation[] adjust (Sheet sheet,
                                       Glyph glyph,
                                       Evaluation[] evals)
    {
        final List<double[]> found = of(sheet);

        if (found == null) {
            return evals;
        }

        final Rectangle b = glyph.getBounds();
        final double area = Math.max(1.0, (double) b.width * b.height);
        Evaluation mine = null;
        final Set<Shape> seen = EnumSet.noneOf(Shape.class);
        boolean dot = false;

        for (double[] d : found) {
            final Shape shape = byCode.get((int) d[4]);
            final boolean isDot = DOTS.contains((int) d[4]);

            if ((shape == null && !isDot) || d[5] < SURE) {
                continue;
            }

            final double w = Math.min(b.x + b.width, d[2]) - Math.max(b.x, d[0]);
            final double h = Math.min(b.y + b.height, d[3]) - Math.max(b.y, d[1]);

            if (w <= 0 || h <= 0) {
                continue;
            }

            final double overlap = w * h;
            final double dArea = Math.max(1.0, (d[2] - d[0]) * (d[3] - d[1]));

            if (overlap >= 0.5 * area) {
                if (shape != null) {
                    seen.add(shape);
                }

                dot |= isDot;
            }

            if (shape != null && overlap >= COVER * area && overlap >= COVER * dArea
                    && (mine == null || d[5] > mine.grade)) {
                mine = new Evaluation(shape, d[5]);
            }
        }

        final List<Evaluation> out = new ArrayList<>();

        if (mine != null) {
            out.add(mine);
        }

        for (Evaluation e : evals) {
            if (mine != null && e.shape == mine.shape) {
                continue;
            }

            // (the classifier names a dot only as a dot: which kind is decided later)
            if ((KINDS.contains(e.shape) && !seen.contains(e.shape)) || (e.shape == Shape.DOT_set && !dot)) {
                if (UNSEEN > 0) {
                    out.add(new Evaluation(e.shape, e.grade * UNSEEN));
                }
            } else {
                out.add(e);
            }
        }

        out.sort((x, y) -> Double.compare(y.grade, x.grade));

        return out.toArray(new Evaluation[0]);
    }

    /** The symbols found on the sheet, or null when none were given. */
    private static synchronized List<double[]> of (Sheet sheet)
    {
        final String dir = System.getenv("MUSICPDF_DETECTED");

        if (dir == null || dir.isEmpty()) {
            return null;
        }

        final int number = sheet.getStub().getNumber();

        if (!pages.containsKey(number)) {
            List<double[]> list = null;

            try {
                final Path file = Path.of(dir, "sheet-" + number + ".tsv");

                if (Files.exists(file)) {
                    list = new ArrayList<>();

                    for (String line : Files.readAllLines(file)) {
                        final String[] f = line.trim().split("\\s+");

                        if (f.length == 6) {
                            list.add(Arrays.stream(f).mapToDouble(Double::parseDouble).toArray());
                        }
                    }
                }
            } catch (Exception ex) {
                list = null;
            }

            pages.put(number, list);
        }

        if (byCode == null) {
            final BravuraSymbols font = new BravuraSymbols();
            final Map<Integer, Shape> map = new HashMap<>();

            for (Shape shape : KINDS) {
                final int[] code = font.getCode(shape);

                if (code != null && code.length == 1) {
                    map.putIfAbsent(code[0], shape);
                }
            }

            byCode = map;
        }

        return pages.get(number);
    }
}
