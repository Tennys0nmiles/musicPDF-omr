//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                        R e s t I n t e r                                       //
//                                                                                                //
//------------------------------------------------------------------------------------------------//
// <editor-fold defaultstate="collapsed" desc="hdr">
//
//  Copyright © Audiveris 2026. All rights reserved.
//
//  This program is free software: you can redistribute it and/or modify it under the terms of the
//  GNU Affero General Public License as published by the Free Software Foundation, either version
//  3 of the License, or (at your option) any later version.
//
//  This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
//  without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
//  See the GNU Affero General Public License for more details.
//
//  You should have received a copy of the GNU Affero General Public License along with this
//  program.  If not, see <http://www.gnu.org/licenses/>.
//------------------------------------------------------------------------------------------------//
// </editor-fold>
package org.audiveris.omr.sig.inter;

import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.math.GeoUtil;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sheet.rhythm.Measure;
import org.audiveris.omr.sig.relation.Containment;
import org.audiveris.omr.sig.relation.Link;
import org.audiveris.omr.sig.ui.AdditionTask;
import org.audiveris.omr.sig.ui.UITask;
import org.audiveris.omr.util.HorizontalSide;
import org.audiveris.omr.util.WrappedBoolean;
import org.audiveris.omr.util.Wrapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.xml.bind.annotation.XmlRootElement;

/**
 * Class <code>RestInter</code> represents a rest note.
 *
 * @author Hervé Bitteur
 */
@XmlRootElement(name = "rest")
public class RestInter
        extends AbstractNoteInter
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(RestInter.class);

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * No-argument constructor meant for JAXB (and dummy measure).
     */
    protected RestInter ()
    {
    }

    /**
     * Creates a new RestInter object.
     *
     * @param glyph underlying glyph
     * @param shape rest shape
     * @param grade evaluation value
     * @param staff the related staff
     * @param pitch the rest pitch
     */
    public RestInter (Glyph glyph,
                      Shape shape,
                      Double grade,
                      Staff staff,
                      Double pitch)
    {
        super(glyph, null, shape, grade, staff, pitch);
    }

    //~ Methods ------------------------------------------------------------------------------------

    //--------//
    // accept //
    //--------//
    @Override
    public void accept (InterVisitor visitor)
    {
        visitor.visit(this);
    }

    //----------//
    // getChord //
    //----------//
    /**
     * Report the containing rest chord.
     *
     * @return containing rest chord
     */
    @Override
    public RestChordInter getChord ()
    {
        return (RestChordInter) getEnsemble();
    }

    //--------//
    // preAdd //
    //--------//
    @Override
    public List<? extends UITask> preAdd (WrappedBoolean cancel,
                                          Wrapper<Inter> toPublish)
    {
        // Standard addition task for this rest
        final List<UITask> tasks = new ArrayList<>(super.preAdd(cancel, toPublish));

        // Wrap this rest within a rest chord
        final RestChordInter restChord = new RestChordInter(null);
        restChord.setManual(true);
        restChord.setStaff(staff);

        tasks.add(
                new AdditionTask(
                        staff.getSystem().getSig(),
                        restChord,
                        getBounds(),
                        Arrays.asList(new Link(this, new Containment(), true))));

        return tasks;
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //-------------//
    // createValid //
    //-------------//
    /**
     * Try to create a Rest inter.
     * <p>
     * A rest cannot be too close abscissa-wise to a head-chord.
     *
     * @param glyph            underlying glyph
     * @param shape            precise shape
     * @param grade            evaluation value
     * @param system           the related system
     * @param systemHeadChords abscissa-ordered list of head-chords in this system
     * @return the created instance or null if failed
     */
    public static RestInter createValid (Glyph glyph,
                                         Shape shape,
                                         double grade,
                                         SystemInfo system,
                                         List<Inter> systemHeadChords)
    {
        final Point centroid = glyph.getCentroid();

        // Pick up the closest staff
        final Staff closestStaff = system.getClosestStaff(centroid);

        if ((closestStaff == null) || closestStaff.isTablature()) {
            return null;
        }

        // (musicPDF) Between the two staves of a part, take the staff of the notes beside it
        final Staff restStaff = gapStaff(closestStaff, glyph.getBounds(), centroid, system,
                systemHeadChords);

        final Measure measure = restStaff.getPart().getMeasureAt(centroid);

        if (measure == null) {
            return null;
        }

        // Check horizontal position WRT head-chords
        final int minDx = system.getSheet().getScale().toPixels(constants.minInterChordDx);
        final Rectangle glyphBox = glyph.getBounds();
        final Point2D restCenter = GeoUtil.center2D(glyphBox);
        final Rectangle fatBox = new Rectangle(glyphBox);
        fatBox.grow(minDx, 0);

        // All head-chords in staff measure
        final int left = measure.getAbscissa(HorizontalSide.LEFT, restStaff);
        final int right = measure.getAbscissa(HorizontalSide.RIGHT, restStaff);
        final List<Inter> measureChords = Inters.inters(systemHeadChords, (Inter inter) -> {
            if (inter.getStaff() != restStaff) {
                return false;
            }

            final Point center = inter.getCenter();

            return (center.x > left) && (center.x <= right); // Away from left, include right
        });

        for (Inter chord : measureChords) {
            if (fatBox.intersects(chord.getBounds())) {
                double dx = chord.getCenter2D().getX() - restCenter.getX();

                if (Math.abs(dx) < minDx) {
                    if (glyph.isVip() || logger.isDebugEnabled()) {
                        logger.info("Discarded stuck rest candidate glyph#{}", glyph.getId());
                    }

                    return null; // Failure
                }
            }
        }

        // Pitch value WRT staff
        final double restPitch = restStaff.pitchPositionOf(centroid);

        RestInter restInter = new RestInter(glyph, shape, grade, restStaff, restPitch);
        restStaff.addNote(restInter);

        return restInter;
    }

    //----------//
    // gapStaff //
    //----------//
    /**
     * (musicPDF) For a rest lying in the gap between two staves of the same part, clear of
     * both, report the staff it belongs to: the staff of the notehead nearest to it,
     * vertically, among the head-chords just beside it.
     * <p>
     * In piano music with two voices a hand, a rest of the left hand's upper voice is often
     * printed high above the lower staff, nearer to the upper one; the closest staff alone
     * would give it to the wrong hand and spoil the rhythm of both.
     *
     * @param closest          the staff closest to the rest
     * @param box              the rest's bounds
     * @param centroid         the rest's centroid
     * @param system           the containing system
     * @param systemHeadChords the system's head-chords
     * @return the staff to use
     */
    private static Staff gapStaff (Staff closest,
                                   Rectangle box,
                                   Point centroid,
                                   SystemInfo system,
                                   List<Inter> systemHeadChords)
    {
        final Staff above = system.getStaffAtOrAbove(centroid);
        final Staff below = system.getStaffAtOrBelow(centroid);

        if ((above == null) || (below == null) || (above == below)
                || (above.getPart() != below.getPart()) || above.isTablature()
                || below.isTablature()) {
            return closest;
        }

        final int interline = system.getSheet().getScale().getInterline();
        final double toAbove = centroid.y - above.getLastLine().yAt(centroid.x);
        final double toBelow = below.getFirstLine().yAt(centroid.x) - centroid.y;

        if ((toAbove < interline) || (toBelow < interline)) {
            return closest; // Just outside a staff: it is that staff's
        }

        // A rest whose ink comes to within half a space of one staff (a sixteenth rest
        // standing on the lower staff's top line) is that staff's
        final double gapAbove = box.y - above.getLastLine().yAt(centroid.x);
        final double gapBelow = below.getFirstLine().yAt(centroid.x) - (box.y + box.height);

        if ((gapBelow < 0.5 * interline) != (gapAbove < 0.5 * interline)) {
            return (gapBelow < 0.5 * interline) ? below : above;
        }

        Staff best = closest;
        double bestDy = Double.MAX_VALUE;

        for (Inter inter : systemHeadChords) {
            final Staff staff = inter.getStaff();

            if ((staff != above) && (staff != below)) {
                continue;
            }

            final double dx = inter.getCenter().x - centroid.x;

            if ((dx < -constants.gapRestDxBefore.getValue() * interline)
                    || (dx > constants.gapRestDxAfter.getValue() * interline)) {
                continue;
            }

            for (Inter head : ((AbstractChordInter) inter).getNotes()) {
                final double dy = Math.abs(head.getCenter().y - centroid.y);

                if (dy < bestDy) {
                    bestDy = dy;
                    best = staff;
                }
            }
        }

        return best;
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Double suspiciousPitchPosition = new Constant.Double(
                "PitchPosition",
                2.0,
                "Maximum absolute pitch position for a rest to avoid additional checks");

        private final Scale.Fraction minInterChordDx = new Scale.Fraction(
                0.5,
                "Minimum horizontal delta between two chords");

        private final Constant.Double gapRestDxBefore = new Constant.Double(
                "interline",
                2.0,
                "(musicPDF) How far left a chord may be to vote for a rest between staves");

        private final Constant.Double gapRestDxAfter = new Constant.Double(
                "interline",
                4.0,
                "(musicPDF) How far right a chord may be to vote for a rest between staves");
    }
}
