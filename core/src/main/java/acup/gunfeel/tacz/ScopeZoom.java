// SPDX-License-Identifier: GPL-3.0-only
// Copied from TaCZ (Timeless and Classics Zero), MCModderAnchor/TACZ and contributors, GPL-3.0.
// https://github.com/MCModderAnchor/TACZ, revision b971bad, src/main/java/com/tacz/guns/: magnificationToFov and
// zoomSensitivityRatio of util/math/MathUtil.java, easeInExpo of util/math/Easing.java, zoomed of
// client/event/CameraSetupEvent.java (applyScopeMagnification), sensitivity of mixin/client/MouseHandlerMixin.java
// (reduceSensitivity).
// Changes: the package; zoomed and sensitivity are given the zoom, the aiming and the field of view and give a number
// back, where TaCZ's ask its gun and change its event; the settings are TaCZ's defaults (the screen distance 1.33, the
// sensitivity's multiplier 1, which is left out).
package acup.gunfeel.tacz;

public final class ScopeZoom {
    private static final double SCREEN_DISTANCE_COEFFICIENT = 1.33D;

    private ScopeZoom() {
    }

    public static double magnificationToFov(double magnification, double currentFov) {
        double currentTan = Math.tan(Math.toRadians(currentFov / 2));
        double newTan = currentTan / magnification;
        return Math.toDegrees(Math.atan(newTan)) * 2;
    }

    public static double zoomSensitivityRatio(double currentFov, double originFov, double coefficient) {
        return Math.atan(Math.tan(Math.toRadians(currentFov / 2)) * coefficient) /
                Math.atan(Math.tan(Math.toRadians(originFov / 2)) * coefficient);
    }

    public static double easeInExpo(double x) {
        if (x <= 0) {
            return 0;
        }
        if (x >= 1) {
            return 1;
        }
        return Math.pow(2, 10 * x - 10);
    }

    /** the world's field of view through a scope of {@code zoom}, aimed by {@code progress} */
    public static double zoomed(double zoom, double progress, double fov) {
        return magnificationToFov(1 + (zoom - 1) * easeInExpo(progress), fov);
    }

    /** what is left of the mouse's turn there */
    public static double sensitivity(double zoom, double progress, double fov) {
        return zoomSensitivityRatio(zoomed(zoom, progress, fov), fov, SCREEN_DISTANCE_COEFFICIENT);
    }
}
