package acup.gunfeel.compat;

import java.util.List;
import java.util.Map;

/**
 * 1.21.1's: Feature's lists and the mixins and classes only this version has. The bots' mixins into Minecraft are here
 * too: they hand DE's render states about, so with the bots off they have to go with the rest.
 */
public final class VersionSystems {
    public static final Systems SYSTEMS = new Systems(
            Map.of(
                    Feature.MODEL_HITBOXES, List.of("GlyphidGeometryAccess", "MixinBackportGeometryHits", "MixinBackportModelHits"),
                    Feature.CASINGS, List.of("MixinCasingState", "CasingInstanceAccess"),
                    Feature.MOB_AI, List.of("MixinAiGunClock", "MixinBotRenderData", "MixinBotExtract", "MixinBotState1211",
                            "MixinBotRender1211", "MixinBotHand1211", "MixinBotArmour1211", "MixinBotPosing1211", "MixinBotLayer1211", "MixinBotDrowned"),
                    Feature.GL54, List.of("MixinDeGunItems", "MixinDeGunDraw"),
                    Feature.BALANCE, List.of("ReceiverAccess"),
                    Feature.ROWS, List.of("MixinRowNumbers", "MixinRowName", "MixinRowSkin", "MixinRowItem", "MixinRowImpact"),
                    Feature.MACHINE_MESH, List.of("MixinHbmVisual"),
                    Feature.MINI_NUKE_CLOUD, List.of("MukePayloadAccess"),
                    // what a big blast costs, as the count of its particles
                    Feature.SCOPES, List.of("MixinScopeGlass", "MixinScopedGuns", "MixinScopePicture", "MixinScopeFov", "MixinScopeStg77"),
                    Feature.BLAST_PARTICLES, List.of("MixinNukeRays")),
            Map.of(
                    Feature.CASINGS, List.of("NtmCasings"),
                    Feature.SCOPES, List.of("ScopeGlass", "LensCapture", "ScopeCamera"),
                    Feature.MORE_GUNS, List.of("OwnGuns", "GunStrikes", "GunParts", "ItemRenderOwnGun", "OwnGunsClient"),
                    Feature.ROWS, List.of("RowParts", "RowSkins", "RowReader", "RowKeyPayload", "RowTip", "RowStore", "RowKeeper",
                            "RowStackPayload", "RowTurnPayload", "RowSkinPayload", "RowLayer"),
                    Feature.MOB_AI, List.of("AiGunClock", "BotStateHolder", "BotPosing", "BotRenderData", "BotAnimation"),
                    Feature.BLAST_PARTICLES, List.of("NukeRays")));

    private VersionSystems() {
    }
}
