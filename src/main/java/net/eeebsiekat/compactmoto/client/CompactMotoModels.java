package net.eeebsiekat.compactmoto.client;

import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.eeebsiekat.compactmoto.CompactMoto;

/**
 * Partial models for the compact chain drive, ported over from
 * CreateTransmission's transmission chain so the two blocks share the same
 * look: a closed chain loop (CT's chain.json), a loop bridging to a
 * neighbouring chain run (chain_connected.json) and the loop wrapped around
 * a belt shaft (chain_belt.json), plus the little shaft stub.
 */
public class CompactMotoModels {

    public static final PartialModel CHAIN_SHAFT = model("compact_chain_drive/chain_shaft");
    public static final PartialModel CHAIN = model("compact_chain_drive/chain");
    public static final PartialModel CHAIN_CONNECTED = model("compact_chain_drive/chain_connected");
    public static final PartialModel CHAIN_BELT = model("compact_chain_drive/chain_belt");

    private CompactMotoModels() {}

    /** Initializes the class static fields. */
    public static void init() {
        CompactMoto.LOGGER.info("Loading partial models for " + CompactMoto.MOD_ID);
    }

    private static PartialModel model(String path) {
        return PartialModel.of(CompactMoto.asResource("block/" + path));
    }
}
