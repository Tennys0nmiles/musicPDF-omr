# Changes from Audiveris 5.11.0

This file lists every change this copy makes to Audiveris 5.11.0
(upstream tag `5.11.0`, commit 9e1e55cd2746037d059345881c53e6a6754bffbd).

## 2026-12-08

- Packaging: Java heap capped at 2 GB (was 8 GB); on macOS no Dock icon
  (`-Dapple.awt.UIElement=true`), since musicPDF runs it in the background; vendor name
  says this is a modified copy.
- GitHub workflows: upstream's publishing workflows (winget, scoop, flatpak, handbook,
  schema doc, draft release, purges) removed; `release.yml` builds the four installers
  musicPDF uses and attaches them to a release of this repository.

## 2026-12-09

- Braces: the curvature that tells a brace from a bracket or barline is measured only
  beside the staff (`BarsRetriever.lookForBracePeak`, new
  `Filament.getMeanCurvature(yMin, yMax)`). The filament may run on along the brace's
  straight middle stretch, and in tall systems (two staves far apart) that made the brace
  look straight, so its staves were read as two separate parts ("No brace partner").
- Rests between the two staves of a part (`RestInter.createValid`, new `gapStaff`): a rest
  lying in the gap, clear of both staves by more than a staff space, now goes with the
  staff of the notehead nearest to it among the chords just beside it, instead of simply
  the closest staff. Piano editions often print a rest of the left hand's upper voice high
  above the lower staff, nearer the upper one, which gave it to the wrong hand and broke
  the rhythm of both hands in every such bar.
  A rest whose ink comes within half a space of one of the two staves (a sixteenth rest
  standing on the lower staff's top line) stays with that staff: measured from its centre
  alone it looked clear of both, and the notes above took it.
- Build workflow: keeps the built `audiveris.jar` as an artifact for 14 days, to try a
  change in musicPDF before making a release.
- Beam hooks on half notes (`SigReducer.checkHooksHaveStem`, new `onVoidHeadsOnly`): a
  beam hook whose stems bear only void heads (none mirrored) is removed. Half notes take
  no beam; such a "hook" is most often a half rest of another voice touching the stem's
  end, and it made the chord a quarter note (Satie, Gymnopédie 1, bars 2-4).
- Fractions without overflow (`Rational`, new `of`): sums, products and divisions are worked
  out in long integers and reduced. Two denominators of 65536, from a chord credited with
  absurdly many beams, multiplied to 0 in a tuplet's total; the "Denominator is zero" that
  followed stopped the whole book, and with it every page of the score.
- Release workflow: the Apple Silicon installer is built on `macos-15`.
- Whole notes in either main music font (`NoteHeadsBuilder`, new `otherCatalog`,
  `equivalentPointSize`, constant `tryOtherWholeNotes`): a whole note is matched with the
  sheet font's template and with the other main font's (Leland for Bravura, Bravura for
  Leland), sized to the same black heads, keeping the better match. Leland's whole note
  (MuseScore's) is narrower against its black heads than Bravura's: read with Bravura's
  shapes, not one whole note of a MuseScore page was seen.

## 2026-12-10

- Two voices sharing a stem (`SigReducer.analyzeChords`, new `excludeClose`, `clustered`,
  constants `allowMixedStemHeads`, `maxMixedHeadGap`, `maxClusterGap`;
  `ChordsBuilder.connectHead`, `HeadLinker` new `otherVoiceHead`, constants
  `allowMixedStemHeads`, `minMixedHeadGap`, `minMixedHeadGrade`): a stem built from one end now also takes a
  sure head (grade 0.6 or more) of the other kind (black for void, void for black) lying along it, a third or
  more from the starting head; on an unbeamed stem, a sure black head and a sure void head
  a third or more apart (heads that do not overlap) no longer exclude each other, and heads of one
  kind support each other only within a cluster (no gap over a fifth); a head of another
  duration than
  the chord already on its stem starts a second chord on that stem. Engravers put a
  quarter-note melody note on the stem of a half-note chord (MuseScore's Gymnopédie 1):
  the black head was read void to match the chord, the melody's quarter became a half,
  and the next melody note, finding the bar full, was dropped.

- Export keeps every measure (`PartwiseBuilder.processMeasure`, `WedgeIterators`,
  `processKey`): a measure whose export failed was removed from its part, so the part had
  fewer measures than the others and every later measure stood against the wrong measure of
  the other parts (a voice and piano song read 7 bars of 74 right). It is now kept with what
  was written of it. And the two failures seen: a hairpin on a chord left out of the
  measure's time (no time offset) is skipped, and a key cancel (naturals alone, no fifths)
  is written as the key of no sharps or flats.

- Barlines with an arpeggio against them (`BarsRetriever.completePartialColumns`,
  `StaffProjector.rescuePeak`): a staff's barline peak is refused when there is black right
  beside it (to tell stems with noteheads from barlines), and an arpeggio drawn against the
  barline (MuseScore) is such black; the column, partial, was then deleted with the
  barline of every other staff, two measures were read as one and the second one's notes
  were dropped (Mahler, Kindertotenlieder 2). A partial column is now completed where every
  staff it misses shows a peak at its abscissa that passes every other test.

- Chords the rhythm could not place (`PartwiseBuilder.processUntimedChords`): a chord with no
  time offset is in no voice, so it was never written and its notes were lost (whole runs of
  a bar in dense piano writing, Strauss's Cäcilie). They are now written in a voice of their
  own per staff, each at the time of a placed slot above or below it, or else at a time in
  proportion between the placed slots around it. The rhythm is a guess; the pitches are read.

- Barlines with an arpeggio touching them (`StaffProjector.createCorePeak`,
  `BarsRetriever.isHeldByColumn`): where the arpeggio touches the barline itself, the
  barline is taken as the columns black over the whole staff height; and a barline peak
  whose traced line reaches past the system's top or bottom staff (the arpeggio's ends) is
  no longer removed as a stem when it belongs to a full column of 3 staves or more, or of
  2 staves joined across the gap: removing it removed the barline of every staff.

## 2026-12-16

- Braces on photos (`BraceInter.getBounds`): a brace that cannot be matched to the staves
  beside it (a photo's slant) keeps its own box; the null bounds it had stopped the whole
  page (release mp8).
- Slurs on a sheet left with no staff (`ArcRetriever.isStaffArc`): the nearest staff is
  null when every staff of a sheet was dropped as unreadable; the arc is then simply no
  staff line. The null stopped the export of the whole book, every page lost (a printed
  and scanned song's fourth page). The same for a slur's end on such a sheet
  (`SlursBuilder.purgeStaffLines`), where the null lost the sheet's slurs.
- A sheet whose processing fails (`Book.transcribe`) is flagged invalid, as a sheet with no
  music is, and the book's other sheets are still exported. Any error on one sheet (a chain
  of nulls on a sheet that lost all its staves: arcs, slur ends, segments, ties) made the
  whole book's export refuse, every page lost.
- A sheet left out (invalid: no music, or its processing failed) no longer breaks the book
  into separate scores (`Book.createScores`); only a movement start does. musicPDF reads one
  piece, and refused the split.
- Removing an inter (`SIGraph.removeVertex`) takes its edges one at a time, each only while
  still in the graph. A listener told of one edge's removal (an augmentation dot's
  relations) can remove another of the same inter's edges, and the graph's own loop over a
  copy then failed on the edge already gone ("no such edge in graph: Exclusion" while
  reducing exclusions): the sheet was lost (a curled phone photo, every bar).
