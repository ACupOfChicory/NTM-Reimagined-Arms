package acup.gunfeel;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * A Flywheel instance whose shader bends it past its own matrix (NTM NEXT 1.0.5's glyphids: MixinGlyphidInstance). Its
 * matrix alone is the whole mob's: taken for the part's, every leg would be met where it hangs on the unbent model.
 */
public interface JointedPose {
    /** the part's matrix as the shader makes it, of the instance's own */
    Matrix4f gunfeel$bent(Matrix4fc own);
}
