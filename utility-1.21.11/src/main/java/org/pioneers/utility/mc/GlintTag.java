package org.pioneers.utility.mc;

/** carries whose glint something has from when it is queued to when it is drawn */
public interface GlintTag {
    GlintLooks.Owner pioneers$glint();

    void pioneers$glint(GlintLooks.Owner owner);
}
