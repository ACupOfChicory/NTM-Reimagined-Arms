package acup.ntmarms.compat;

import java.util.List;

// The mod's systems and what each takes from NTM: its mixins into NTM (ntmarms-hbm.mixins.json) and the mod classes
// that call NTM directly. If NTM is not a tested version and one of them does not fit it, the whole system is turned
// off (see Compat); a mixin shared by systems turns all of them off. A class calling NTM that is in no list belongs
// to CORE, and CORE off turns everything off. The tests check every NTM mixin is here, and the lang keys
// ntmarms.feature.<id> in ru_ru and en_us.
public enum Feature {
    CORE("core", List.of(), List.of("NtmArms", "NtmArmsMod", "Config", "GunDump", "BlockDump")),
    MODEL_HITBOXES("model_hitboxes", List.of("MixinNtmMeshHits", "MixinGlyphidInstance", "MixinGlyphidModelHits", "MixinMobObjModelHits", "MixinMobModelHits", "MixinGpuEntityGeometry", "MixinHeadDamage"),
            List.of("NtmMeshHits", "MobObjPose", "ModelMeshCapture", "SubmittedModelGeometry", "MobStageCleanup", "HeadDamage")),
    HOLD_AIM("hold_aim", List.of("MixinHoldAim", "MixinAimButton", "MixinHeldGunKeys", "MixinAimKeyPacket", "MixinAimReturn"), List.of("ReaimTimes", "AimButton", "HeldGunKeys", "AimReturns", "HeldKeysStand")),
    BULLETS("bullets", List.of("MixinBulletServer", "MixinThrowableHit", "MixinBulletRest", "MixinLegacyBullet", "MixinMassHit", "MixinWaterBullet", "MixinWaterMuffle", "MixinBeamModelQuery", "MixinBeamBlocks", "MixinBeamTurretSight", "MixinBeamTauon", "MixinBeamMaxwell", "MixinBeamTesla", "TurretMaxwellAccess", "MixinExplosiveBullet", "MixinExplosionContext", "MixinExplosiveProcessor", "MixinWaterBlast", "MixinWaterBlastProcessor", "MixinBlastPartsStandard", "MixinWaterImpact", "MixinWaterFire", "MixinWaterFireRocket", "MixinWaterFireFlamer"),
            List.of("BulletServer", "PassableClip", "Cells", "Cladding", "Structures", "BulletFx", "BulletRules", "ExplosiveAmmo", "ExplosiveDamage", "LegacyBullets", "BeamServer", "BeamTurrets")),
    RICOCHET_SOUND("ricochet_sound", List.of("MixinRicochetSound"), List.of()),
    SPREAD("spread", List.of("MixinLegoSpread"), List.of("Spread")),
    AMMO_CHOICE("ammo_choice", List.of("MixinAmmoLock", "MixinShellsAtOnce", "MixinAmmoLockBelt", "MixinGunKeysRadial"),
            List.of("AmmoLock", "ShellsAtOnce", "AmmoLockKey", "RadialMenu", "RadialMenuEntries", "AmmoStats", "AmmoSelectPayload", "AmmoLockPayload")),
    RECOIL("recoil", List.of("MixinItemGunBaseNT", "GunRecoilAccess", "MixinHbmAnimations", "MixinGunRenderState", "GunChannelAccess"), List.of("CameraRecoil", "ModelRecoil")),
    ARMS("arms", List.of("MixinItemRenderWeaponBase", "MixinGunAim", "MixinGunAimBy", "MixinWholeModelGuns", "MixinHbmAnimations", "MixinGunClientState", "MixinG3Inspect"),
            List.of("Arms", "ShellsInHand", "GunClips", "GunMotion", "Grips", "GunGeometry", "GripCommand", "ArmAnimationPreview", "NtmAnimState", "ArmEditorScreen", "WeaponSway", "WalkSprint", "GunAtWall", "GunWallStand", "PistolHold", "HipPlace", "GunScope", "PunchyCompat", "PunchyMovesCompat")),
    HUD("hud", List.of("MixinClientRegistry"), List.of("Hud", "Silhouette", "GunGeometry")),
    INSTANT_SWITCH("instant_switch", List.of("MixinHbmAnimationPayload"), List.of("InstantSwitch")),
    CLICK_AIM("click_aim", List.of("MixinClickAim"), List.of("ClickAim")),
    TRACERS("tracers", List.of("MixinLegoClient", "MixinRenderBulletMK4", "MixinMuzzleFlash"), List.of("Tracers", "ShotPayload", "ImpactHolePayload", "ExplosiveAmmo")),
    MACHINE_MESH("machine_mesh", List.of(), List.of("MeshShapes", "ModelShapes", "RenderedMesh")),
    MARESLEG("maresleg", List.of("MixinGunConfigAnims", "MixinShotPace", "MixinPacedAnimation", "AnimationSequenceAccess"), List.of("PacedAnimation", "GunClips", "GunMotion")),
    ROWS("rows", List.of("MixinRowNumbers", "MixinRowParts", "MixinRowName", "MixinRowSkin", "MixinRowItem", "MixinRowImpact"),
            List.of("StackRows", "RowParts", "RowSkins", "RowReader", "RowKeyPayload", "RowTip", "RowStore", "RowKeeper", "RowStackPayload", "RowTurnPayload", "RowSkinPayload", "RowLayer")),
    SPRINT_FIRE("sprint_fire", List.of("MixinSprintFireClick", "MixinSprintFireDecider", "MixinSprintFireGun"), List.of("SprintFire", "KeyShots")),
    SPECTATOR("spectator", List.of("MixinSpectatorGun", "MixinSpectatorKeys", "MixinSpectatorHud"), List.of("SpectatorGuns", "SpectatorStand")),
    GL54("gl54", List.of("MixinAmmoPress", "MixinAmmoPressScreen", "MixinGasCorrosion", "MixinArmorSets", "MixinGasAim"), List.of("PressLoading", "PressSync", "PressScreenExtras", "PressLayoutsPayload", "Gl54Items", "Gl54Gun", "Gl54Ammo", "Gl54Grenade", "FragBurst", "FragFx", "GrenadeType", "GrenadeMagazine", "MagItem", "MagTint", "MagMenu", "MagScreen", "Gl54SelectPayload", "Gl54Hud", "Gl54Anim", "Gl54Orchestra", "Gl54Casing", "Gl54Held", "Gl54CasePayload", "Gl54CaseClient", "Gl54Server", "Gl54Client", "ItemRenderGl54", "Gl54Range", "Gl54Fuse", "Gl54Reflex", "ReflexDraw", "ReflexMarks", "ReflexMath", "Gl54Laser", "Gl54LaserWorld", "Gl54Ballistics", "Gl54OffsetPayload")),
    // the Mandrake, the Self-Charger and the Nauseator
    MORE_GUNS("more_guns", List.of(), List.of("OwnGuns", "GunStrikes", "GunParts", "ItemRenderOwnGun", "OwnGunsClient")),
    // scopes one looks through, in place of a picture over the screen
    SCOPES("scopes", List.of("MixinScopeGlass", "MixinScopePicture", "MixinScopeFov", "MixinScopeStg77", "MixinScopeSteady"), List.of("LensCut", "ScopeGlass", "LensCapture", "ScopeLens", "ScopeCamera")),
    PRONE("prone", List.of(), List.of("Prone", "ProneClient", "ProneCrawlPayload", "ProneStandPayload", "CrawlKey", "CrawlPitch", "LocalPlayerCrawl", "LivingEntityCrawl", "ProneStand")),
    PRONE_FIRE("prone_fire", List.of("MixinProneFireClick", "MixinProneFireDecider", "MixinProneFireKeys"), List.of("ProneFire", "KeyShots", "ProneFireStand")),
    BALANCE("balance", List.of("MixinBalanceArmor", "MixinBlastGrenadeFilling", "MixinBalanceElectric", "MixinBalanceGunShot", "MixinBalanceGunBeam", "MixinBalanceFinalSub", "MixinBalanceFinalBeamSub", "MixinBalanceGunHit", "MixinReceiver", "MixinBalanceGunTooltip", "MixinArmorAbilities", "MixinArmorEsp", "MixinBalanceShield", "MixinBalanceShieldTick", "MixinBalanceShieldFlask", "MixinBalanceSyringe", "MixinBalanceInsert", "MixinHealSyringe", "MixinHealBlood", "MixinEuphImmunity", "MixinEuphEffects", "MixinRadonTomb", "MixinBalanceDns", "MixinBalanceImmunity", "MixinHurtDoor", "MixinHurtPause", "MixinNamedFragment", "MixinNamedMine", "MixinNamedCharge", "MixinNamedGrenade", "MixinNamedDynamite", "MixinNamedShrapnel", "MixinNamedWave", "MixinNamedBackTesla", "MixinNamedShoulderRocket", "MixinNamedNuclearCreeper", "MixinNamedDigger", "MixinNamedRubble", "MixinNamedUfo", "MixinNamedMass", "MixinNamedCrabs", "MixinSuitShock", "MixinSuitWeapons", "MixinSuitFlight", "MixinMobHurts", "MixinRadBeast", "MixinMeleeAbility", "MixinMeleeSpecial", "MixinMeleeMemespoon", "MixinMeleeFist", "MixinMeleeWhip", "MixinMeleeBoltgun", "MixinMeleeGauntlet", "MixinMeleePellet", "MixinFlamerBurn", "MixinFlamerBurnTick", "MixinFlamerPuddle", "MixinFlamerPuddleSpawn", "MixinFlamerImpact", "MixinBalanceTurretShot", "MixinBalanceTurretFritz", "MixinBalanceTurretBeam", "MixinBalanceTurretTauon", "MixinBalanceTurretSource", "MixinBalanceTurretShell", "MixinNamedBeam", "MixinNamedB92", "MixinNamedB92Beam", "MixinHurtDoorTooltip", "BlastSweepAccess", "BlastRangeAccess", "WeaponBlastAccess", "MixinTurretBlast", "MixinTurretBody", "MixinTurretPlaced", "MixinTurretScreen"), List.of("BalanceArmor", "BalanceFinal", "BalanceGuns", "ArmorAbilities", "BalanceKit", "HealFight", "EuphImmunity", "HurtDoor", "HurtDoorReads", "SuitShock", "MobHurts", "MobHealth", "MeleeHits", "SuitWear", "BalanceTips", "ShotTips", "TurretBlasts", "TurretMending")),
    GUN_MECHANISMS("gun_mechanisms", List.of("MixinMechanismAutogen"), List.of("GunMechanisms", "MechanismCheck")),
    MOB_AI("mob_ai", List.of("MixinAiFbi", "MixinFbiPath", "MixinAiDummy", "MixinAiSmoke", "MixinAiLeanShot", "MixinBotModel", "MixinBotSuitFit", "MixinAiRadiation", "MixinCarvedBlock"), List.of("SuitBend", "ArmorInstances", "AiGunner", "AiCommand", "AiKitCommand", "AiCheckKit", "AiCheckSpread", "AiCheckAim", "AiCheckRecoil", "FightLook", "GunScope")),
    SUPPRESSION("suppression", List.of("MixinSuppressionBlast"), List.of("Suppression", "SuppressionServer", "SuppressionStand")),
    SHOCK("shock", List.of("MixinShockSpread"), List.of("ShockAmmo", "ShockServer", "ShockStand")),
    RUBBER_SLUG("rubber_slug", List.of(), List.of("RubberSlug", "RubberServer", "RubberGun", "RubberDownPayload", "NewAmmo")),
    DUPLEX("duplex", List.of("MixinDuplexShot"), List.of("Duplex", "NewAmmo")),
    NUCLEAR_BMG50("nuclear_bmg50", List.of("MixinNuclearWear", "MixinNuclearCanFire"), List.of("NuclearBmg", "NuclearFx", "NewAmmo", "NewAmmoStand")),
    GUNSHOT_RANGE("gunshot_range", List.of("MixinGunshotRange"), List.of("GunshotRange")),
    CASINGS("casings", List.of("MixinCasingDraw", "MixinCasingSleep"), List.of("CasingCull", "CasingInstances")),
    BLAST_PARTICLES("blast_particles", List.of("MixinBlastParticleCap"), List.of("ParticleStand")),
    THERMAL_OUTLINES("thermal_outlines", List.of("MixinThermalEdges"), List.of("BoxEdges")),
    MINI_NUKE_CLOUD("mini_nuke_cloud", List.of("MixinMiniNukeSend", "MixinMiniNukeShell", "MixinMiniNukeSize", "MixinMiniNukeParams", "MixinMiniNukeMk5", "MixinMiniNukeCreeper", "MixinMiniNukeTorex", "MixinMiniNukeFx"), List.of("MiniNukeCloud", "MiniNukeStand")),
    FLAMER_ARC("flamer_arc", List.of("MixinFritzArc", "MixinFlamerGas"), List.of("FlamerGravity", "FireBulletFlight")),
    AMMO_BAG("ammo_bag", List.of("MixinAmmoBagOurs"), List.of("AmmoBagOurs")),
    // what the bag gives is in the reloads of AMMO_CHOICE: without those it is an item that does nothing
    UNIVERSAL_BAG("universal_bag", List.of(), List.of("UniversalBag")),
    NTM_GAS("ntm_gas", List.of("MistAccess", "MistCloudAccess", "MixinPhosgeneCreeper", "MixinChemthrowerCloud"), List.of("ChemClouds", "ChemStand")),
    NTM_WP("ntm_wp", List.of("MixinWpGrenade", "MixinWp40mm", "MixinWpRocket", "MixinWpArtillery", "MixinWpHimars"), List.of("WpSmoke", "WpStand")),
    NTM_FIRE("ntm_fire", List.of("MixinFireFlame", "MixinFireAshes", "MixinFireCompose", "MixinFireLinger", "FireLingerAccess", "MixinFireBullet", "MixinFireOver"), List.of("FireOver", "FireSupport")),
    STICKY_FUEL("sticky_fuel", List.of("MixinStickyFuelHit", "MixinDaybreakerFire"), List.of("StickyFuel", "FireLumps")),
    // its mixin is the HUD's (MixinClientRegistry): not listed here, so the crosshair going off leaves the HUD on
    DYNAMIC_CROSSHAIR("dynamic_crosshair", List.of(), List.of("DynamicCrosshair", "CrosshairSpread", "CrosshairClass", "CrosshairStyle", "CrosshairStand")),
    OVERHEAT("overheat", List.of("MixinOverheat", "MixinOverheatDecider", "MixinOverheatTick"), List.of("Overheat", "OverheatServer", "OverheatSmoke", "OverheatClient", "AiCheckOverheat")),
    // the flashes Flywheel draws: NTM's classes for that change more often than its guns, and nothing else goes with them
    GPU_FLASHES("gpu_flashes", List.of("MixinGpuFlash", "MixinItemVisualFlash"), List.of("GpuFlashes")),
    POWDER_SMOKE("powder_smoke", List.of("MixinPowderSmoke"), List.of("PowderSmoke")),
    // NTM's models in the game's buffers (with a shader pack; on 1.21.1 items and guns in others' hands without one too) by
    // the graphics card
    KEPT_PARTS("kept_parts", List.of("MixinKeptGroups"), List.of("KeptParts"));

    public final String id;
    // simple names: mixins in acup.ntmarms.mixin, classes in acup.ntmarms
    public final List<String> mixins, classes;
    private volatile boolean on = true;

    Feature(String id, List<String> mixins, List<String> classes) {
        this.id = id;
        this.mixins = mixins;
        this.classes = classes;
    }

    public boolean on() {
        return on && (this == CORE || CORE.on);
    }

    void set(boolean on) {
        this.on = on;
    }

    public String langKey() {
        return "ntmarms.feature." + id;
    }

    public static Feature byId(String id) {
        for (Feature f : values()) if (f.id.equals(id) || f.name().equals(id)) return f;
        return null;
    }
}
