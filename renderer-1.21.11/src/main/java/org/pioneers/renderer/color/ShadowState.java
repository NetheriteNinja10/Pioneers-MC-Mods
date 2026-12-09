package org.pioneers.renderer.color;

/** Added to every entity render state: which entity it is and where it is drawn, for the shape its shadow takes. */
public interface ShadowState {
    void pioneers$entity(int id);

    void pioneers$drawnAt(double x, double y, double z);

    /** Tells {@link EntityShapes} that the cuboids that follow belong to this entity. */
    void pioneers$begin();
}
