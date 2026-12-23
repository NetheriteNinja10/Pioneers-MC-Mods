package org.pioneers.beta.client;

import java.util.Set;

/** The sounds worth turning down; any other one appears in the list once it has been heard. */
final class SoundIds {
    static final Set<String> ALL = Set.of("random.explode", "random.click", "random.bow", "random.splash", "random.fizz",
            "random.fuse", "random.door_open", "random.door_close", "random.pop", "random.hurt", "ambient.cave.cave",
            "ambient.weather.rain", "ambient.weather.thunder", "fire.fire", "liquid.water", "liquid.lava", "portal.portal",
            "step.stone", "step.wood", "step.gravel", "step.grass", "step.sand", "step.snow", "mob.pig", "mob.cow",
            "mob.chicken", "mob.sheep", "mob.wolf.bark", "mob.zombie", "mob.skeleton", "mob.creeper", "mob.spider",
            "mob.ghast.moan", "mob.ghast.scream", "mob.ghast.fireball", "mob.slime");

    private SoundIds() {
    }
}
