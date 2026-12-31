package acup.ntmarms.compat;

import java.util.List;
import java.util.Map;

/**
 * 1.21.1's: Feature's lists and the mixins and classes only this version has. The bots' mixins into Minecraft are here
 * too: they hand DE's render states about, so with the bots off they have to go with the rest.
 */
public final class VersionSystems {
    public static final Systems SYSTEMS = new Systems(
            Map.ofEntries(
                    Map.entry(Feature.MODEL_HITBOXES, List.of("GlyphidGeometryAccess", "MixinBackportGeometryHits", "MixinBackportModelHits")),
                    Map.entry(Feature.CASINGS, List.of("MixinCasingState", "CasingInstanceAccess")),
                    Map.entry(Feature.MOB_AI, List.of("MixinAiGunClock", "MixinBotRenderData", "MixinBotExtract", "MixinBotState1211",
                            "MixinBotRender1211", "MixinBotHand1211", "MixinBotArmour1211", "MixinBotPosing1211", "MixinBotLayer1211", "MixinBotDrowned")),
                    Map.entry(Feature.GL54, List.of("MixinDeGunItems", "MixinDeGunDraw")),
                    Map.entry(Feature.BALANCE, List.of("ReceiverAccess")),
                    Map.entry(Feature.MACHINE_MESH, List.of("MixinHbmVisual")),
                    Map.entry(Feature.MINI_NUKE_CLOUD, List.of("MukePayloadAccess")),
                    // what a big blast costs, as the count of its particles
                    Map.entry(Feature.SCOPES, List.of("MixinScopedGuns")),
                    Map.entry(Feature.BLAST_PARTICLES, List.of("MixinNukeRays")),
                    Map.entry(Feature.KEPT_PARTS, List.of("MixinKeptGroups", "MixinKeptQuads"))),
            Map.of(
                    Feature.CASINGS, List.of("NtmCasings"),
                    Feature.MOB_AI, List.of("AiGunClock", "BotStateHolder", "BotPosing", "BotRenderData", "BotAnimation"),
                    Feature.BLAST_PARTICLES, List.of("NukeRays"),
                    Feature.KEPT_PARTS, List.of("KeptParts", "KeptQuads")));

    private VersionSystems() {
    }
}
