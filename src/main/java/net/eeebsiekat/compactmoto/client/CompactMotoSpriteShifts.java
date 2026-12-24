package net.eeebsiekat.compactmoto.client;

import net.createmod.catnip.render.SpriteShiftEntry;
import net.createmod.catnip.render.SpriteShifter;
import net.eeebsiekat.compactmoto.CompactMoto;

/**
 * Sprite shifts used to animate the compact chain drive's chain, same
 * technique as CreateTransmission's transmission chain: the static
 * chain_link texture is swapped for the doubled chain_link_scroll texture
 * and the V coordinate is scrolled with the wheel's speed, which makes the
 * links appear to travel along the run.
 */
public class CompactMotoSpriteShifts {

    public static final SpriteShiftEntry CHAIN =
            get("block/chain_link", "block/chain_link_scroll");

    private CompactMotoSpriteShifts() {}

    /** Initializes the class static fields. */
    public static void init() {}

    private static SpriteShiftEntry get(String originalLocation, String targetLocation) {
        return SpriteShifter.get(CompactMoto.asResource(originalLocation),
                CompactMoto.asResource(targetLocation));
    }
}
