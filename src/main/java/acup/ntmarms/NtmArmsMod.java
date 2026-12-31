package acup.ntmarms;

import acup.ntmarms.compat.Compat;
import acup.ntmarms.compat.CompatClient;
import acup.ntmarms.compat.Feature;
import acup.ntmarms.compat.HelloPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// Client: recoil, gun position, HUD, arms, tracers. Server (and single player): hold-to-aim, bullet speed and hits.
@Mod("ntmarms")
public final class NtmArmsMod {
    // Systems that do not fit an untested NTM are off (acup.ntmarms.compat): their listeners check Feature.on()

    public NtmArmsMod(IEventBus modBus, Dist dist, ModContainer container) {
        Compat.setModVersion(container.getModInfo().getVersion().toString());
        DebugLog.setup(!net.neoforged.fml.loading.FMLEnvironment.isProduction());
        // what the players have under the mod's old name, before anything reads it
        OldName.files(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get());
        OldName.files(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("cache"));
        if (dist.isClient()) OldName.keys(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("options.txt"));
        // the settings, before anything reads one; a developer's game goes by the older files too (GameSettings)
        acup.ntmarms.settings.SettingsServer.start(!net.neoforged.fml.loading.FMLEnvironment.isProduction(), dist.isClient());
        if (dist.isClient()) acup.ntmarms.settings.client.SettingsClient.init(container);
        // the one line of the mod's in the game's log at start (a logger of its own, past DebugLog's)
        org.slf4j.LoggerFactory.getLogger("NTM Reimagined Arms").info("NTM Reimagined Arms {}: its own log in {}", Compat.modVersion(), DebugLog.FILE);
        if (!Compat.inRange()) {
            DebugLog.LOGGER.warn("NTM {} is not tested with NTM Reimagined Arms {} (tested: {}); systems off: {}",
                    Compat.hbmVersion(), Compat.modVersion(), Compat.tested(), Compat.offList());
        }
        // the GL-54 grenade launcher, the mod's first item of its own
        if (Feature.GL54.on()) {
            acup.ntmarms.gl54.Gl54Items.register(modBus);
            if (dist.isClient()) acup.ntmarms.gl54.Gl54Client.init(modBus);
        }
        if (Feature.MORE_GUNS.on()) {
            acup.ntmarms.moreguns.OwnGuns.register(modBus);
            if (dist.isClient()) acup.ntmarms.moreguns.OwnGunsClient.init(modBus);
        }
        acup.ntmarms.gas.GasSetup.init(modBus, dist);
        // the hit marker and the damage indicator round the crosshair
        if (dist.isClient()) acup.ntmarms.hitmarker.client.HitMarkerClient.init(modBus);
        if (Feature.SCOPES.on() && dist.isClient()) acup.ntmarms.scope.ScopeCamera.init(modBus);
        // the 12 gauge electroshock shell
        if (Feature.SHOCK.on()) {
            acup.ntmarms.shock.ShockAmmo.register(modBus);
            if (dist.isClient()) acup.ntmarms.shock.client.ShockClient.init(modBus);
        }
        // the mod's other rounds for NTM's guns: the 12 gauge rubber slug, the Duplex 5.56 and 7.62, the nuclear .50
        if (Feature.RUBBER_SLUG.on()) {
            acup.ntmarms.ammo.RubberSlug.register(modBus);
            if (dist.isClient()) acup.ntmarms.ammo.client.RubberClient.init();
        }
        if (Feature.DUPLEX.on()) acup.ntmarms.ammo.Duplex.register(modBus);
        if (Feature.NUCLEAR_BMG50.on()) acup.ntmarms.ammo.NuclearBmg.register(modBus);
        if (Feature.UNIVERSAL_BAG.on()) UniversalBag.register(modBus);
        // Mister Topaz's and the Fritz turret's flame falls as the hand flamer's
        if (Feature.FLAMER_ARC.on()) acup.ntmarms.ammo.FlamerGravity.register(modBus);
        // a flamethrower's napalm and balefire stick to what they hit and keep it burning (StickyFuel)
        // NTM's lingering fires go out when what they burn on is broken (FireSupport)
        if (Feature.NTM_FIRE.on()) acup.ntmarms.fire.FireSupport.register();
        if (Feature.STICKY_FUEL.on()) {
            acup.ntmarms.fire.StickyFuel.register();
            acup.ntmarms.fire.FireLumps.register();
        }
        if (Feature.OVERHEAT.on() && dist.isClient()) acup.ntmarms.heat.client.OverheatClient.init();
        GunWeight.register();
        acup.ntmarms.ai.AiPose.register(modBus);
        BalanceRecipes.register(modBus);
        TurretWear.register(modBus);
        ShellsAtOnce.register(modBus);
        StackRows.register(modBus);
        if (Feature.ROWS.on()) {
            RowReader.register();
            RowKeeper.register();
            if (dist.isClient()) {
                RowLayer.register(modBus);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent.class, RowTip::tooltip);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class, e -> RowSkins.leave());
            }
        }
        //? if >=26 {
        if (Feature.BALANCE.on()) BalanceGuns.followData(modBus);
        //?}
        GunMechanismRecipes.register(modBus);
        acup.ntmarms.moreguns.MoreGuns.register(modBus);
        acup.ntmarms.compat.SystemCondition.register(modBus);
        // the items of the systems that are off: they stay in the world, doing nothing
        acup.ntmarms.compat.StandIns.register(modBus);
        OldNameWorld.register(modBus);
        if (!dist.isClient()) ServerModelShapes.start();
        if (dist.isClient()) {
            modBus.addListener(net.neoforged.neoforge.client.event.AddClientReloadListenersEvent.class,
                    e -> e.addListener(net.minecraft.resources.Identifier.fromNamespaceAndPath("ntmarms", "model_masks"),
                            (net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> ResourceReload.loaded()));
            CompatClient.init();
            // the first explosion of each kind without its loading (classes, textures) in its frame
            ExplosionWarmup.register(modBus);
            modBus.addListener(net.neoforged.neoforge.client.event.AddClientReloadListenersEvent.class,
                    e -> e.addListener(net.minecraft.resources.Identifier.fromNamespaceAndPath("ntmarms", "kept_parts"),
                            (net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> KeptParts.reloaded()));
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent.class, GunWeight::tooltip);
            //? if >=26 {
            BalanceTips.register();
            //?}
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent.class, TurretHits::tooltip);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ComputeFovModifierEvent.class, GunWeight::fov);
            ServerSettingsClient.init();
            // the balance's gun lines on this side's receivers too, by the server's setting while connected to one
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class,
                    e -> {
                        if (Feature.BALANCE.on()) BalanceGuns.sync();
                    });
            NtmArms.init();
            HoleRender.register(modBus);
            if (Feature.POWDER_SMOKE.on()) PowderSmoke.register(modBus);
            RibbonPasses26.register(modBus);
            SmokeFront.register(modBus);
            acup.ntmarms.smoke.client.SmokeLights.register(modBus);
            CasingInstances.register(modBus);
            ArmorInstances.register(modBus);
            ModelDebugRender.register(modBus);
            if (Feature.AMMO_CHOICE.on()) AmmoLockKey.register(modBus);
            if (Feature.PRONE.on()) ProneClient.registerClient(modBus);
            acup.ntmarms.smoke.client.SmokeClientSetup.init(modBus);
            acup.ntmarms.fire.VoxelFire.init(modBus);
            acup.ntmarms.ai.client.AiDebugClient.init();
            if (Feature.MOB_AI.on()) acup.ntmarms.ai.client.AiVoiceClient.init();
            if (Feature.SUPPRESSION.on()) Suppression.init(modBus);
            // the colours of the small nuclear blasts' clouds (MiniNukeCloud)
            if (Feature.MINI_NUKE_CLOUD.on()) acup.ntmarms.nuke.MiniNukeCloud.registerPalettes();
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                    net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class, e -> GunHitClient.clear());
        }
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.RegisterCommandsEvent.class,
                e -> {
                    acup.ntmarms.smoke.SmokeCommand.register(e.getDispatcher());
                    acup.ntmarms.ai.AiCommand.register(e.getDispatcher());
                    acup.ntmarms.ai.imitation.ImitationCommand.register(e.getDispatcher());
                });
        // a vanilla blast (TNT, a creeper, a bed) near players: their suppression scale (NTM's: MixinSuppressionBlast)
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate.class,
                e -> {
                    if (Feature.SUPPRESSION.on()) SuppressionServer.blast(e.getExplosion());
                });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class,
                e -> {
                    if (Feature.BULLETS.on()) BulletServer.tick();
                    ModelMeshPayload.tick();
                    ServerSettingsPayload.tick(e.getServer());
                    acup.ntmarms.settings.SettingsServer.tick(e.getServer());
                    if (Feature.BALANCE.on()) BalanceGuns.sync();
                    acup.ntmarms.ai.imitation.Imitation.tick(e.getServer());
                });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.LevelTickEvent.Post.class,
                e -> {
                    ModelHits.tick(e.getLevel());
                    if (e.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
                        ClientHits.remember(level);
                        PlayerBodies.tick(level);
                        acup.ntmarms.smoke.SmokeClouds.serverTick(level);
                        acup.ntmarms.ai.TacticalMap.tickLevel(level);
                        acup.ntmarms.ai.AiTerrain.tickLevel(level);
                        acup.ntmarms.ai.AiBots.tick(level);
                        acup.ntmarms.ai.AiDebug.tick(level);
                        acup.ntmarms.ai.imitation.FightRecorder.tick(level);
                    }
                });
        acup.ntmarms.ai.AiEvents.register();
        acup.ntmarms.ai.AiUnderFire.init();
        HeadDamage.register();
        acup.ntmarms.hitmarker.HitMarkers.register();
        DamageCap.register();
        HurtDoor.register(new HurtDoorReads());
        SuitShock.register();
        MobHurts.register();
        SuitWear.register();
        MeleeHits.register();
        TurretHits.register();
        TurretMending.register();
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate.class, TurretBlasts::game);
        HurtNamesCheck.register();
        BalanceLog.register();
        BalanceKit.register();
        HealFight.register();
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStartedEvent.class,
                e -> {
                    acup.ntmarms.settings.SettingsServer.started();
                    acup.ntmarms.ai.imitation.Imitation.started(e.getServer());
                });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStoppingEvent.class,
                e -> acup.ntmarms.ai.imitation.Imitation.stopping());
        // the AI's tactical map: what it copied of a chunk goes with the chunk, comes back with it
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.ChunkEvent.Load.class,
                e -> acup.ntmarms.ai.AiEvents.chunk(e.getLevel(), e.getChunk(), true));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.ChunkEvent.Unload.class,
                e -> acup.ntmarms.ai.AiEvents.chunk(e.getLevel(), e.getChunk(), false));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStoppedEvent.class,
                e -> {
                    acup.ntmarms.ai.TacticalMap.forgetAll();
                    acup.ntmarms.ai.AiTerrain.forgetAll();
                    ClientHitsBase.SIGHT.clear();
                });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.ChunkWatchEvent.Sent.class,
                acup.ntmarms.smoke.SmokeNet::watched);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.ChunkWatchEvent.UnWatch.class,
                acup.ntmarms.smoke.SmokeNet::unwatched);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.LevelEvent.Unload.class,
                e -> {
                    if (e.getLevel() instanceof net.minecraft.world.level.Level level) acup.ntmarms.smoke.SmokeClouds.forget(level);
                    if (e.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
                        acup.ntmarms.ai.TacticalMap.forget(level);
                        acup.ntmarms.ai.AiTerrain.forget(level);
                        acup.ntmarms.ai.AiBots.forget(level);
                        acup.ntmarms.ai.AiSquads.forget(level);
                        acup.ntmarms.ai.AiGrenades.forget(level);
                        acup.ntmarms.ai.AiEntry.forget(level);
                        acup.ntmarms.ai.AiClearing.forget(level);
                        acup.ntmarms.ai.AiSupply.forget(level);
                    }
                });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.class,
                e -> {
                    acup.ntmarms.smoke.SmokeNet.forget(e.getEntity().getUUID());
                    acup.ntmarms.ai.AiDebug.forget(e.getEntity().getUUID());
                    ClientHitsBase.SIGHT.left(e.getEntity().getId());
                });
        // before the recipes, which come next: JEI makes its list on getting them, by the server's settings (MoreGuns)
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.OnDatapackSyncEvent.class,
                e -> {
                    if (e.getPlayer() != null) ServerSettingsPayload.join(e.getPlayer());
                });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.class,
                e -> {
                    if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
                        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(sp, HelloPayload.ours());
                        acup.ntmarms.settings.SettingsServer.join(sp);
                    }
                });
        if (Feature.PRONE.on()) Prone.registerServer();
        // the machines' bullet shapes in the jar: their index read meanwhile
        ShapePack.preload();
        BlockDump.registerIfAsked();
        TraceHooks.register(dist);
        modBus.addListener(RegisterPayloadHandlersEvent.class, e -> {
            // not optional: the mod is needed on both sides, so NeoForge turns away a client without it from a server
            // with it and the other way round. The channel's version is the mod's build (515+mc26.2, from git), so a
            // client and a server of different builds do not connect either; NeoForge's screen names the mod (with the
            // server's build) and both versions. Builds made without git (0+mc26.2) connect only to each other.
            PayloadRegistrar r = e.registrar(container.getModInfo().getVersion().toString());
            if (dist.isClient()) {
                r.playToClient(ShotPayload.TYPE, ShotPayload.CODEC, (p, ctx) -> {
                    if (Feature.TRACERS.on()) Tracers.handle(p, ctx);
                    else HitReports.untracked(p);
                });
                r.playToClient(BulletStopPayload.TYPE,BulletStopPayload.CODEC,(p,ctx)->ctx.enqueueWork(()->Tracers.stop(p)));
                r.playToClient(HelloPayload.TYPE, HelloPayload.CODEC, (p, ctx) -> CompatClient.hello(p));
                r.playToClient(ImpactHolePayload.TYPE,ImpactHolePayload.CODEC,(p,ctx)->{
                    if(Feature.TRACERS.on())ctx.enqueueWork(()->Tracers.impact(p));
                });
                r.playToClient(ServerSettingsPayload.TYPE, ServerSettingsPayload.CODEC, (p, ctx) -> ServerSettingsClient.receive(p));
                r.playToClient(RowKeyPayload.TYPE, RowKeyPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> RowSkins.open(p.key())));
                r.playToClient(RowSkinPayload.TYPE, RowSkinPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> RowSkins.show(p)));
                r.playToClient(RowStackPayload.TYPE, RowStackPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> RowLayer.receive(p)));
                r.playToClient(SuitHitPayload.TYPE, SuitHitPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> SuitShock.told(ctx.player(), p)));
                r.playToClient(ProneStandPayload.TYPE, ProneStandPayload.CODEC, (p, ctx) -> {
                    if (Feature.PRONE.on()) ctx.enqueueWork(ProneClient::serverStood);
                });
                r.playToClient(acup.ntmarms.water.WaterBlastPayload.TYPE, acup.ntmarms.water.WaterBlastPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> p.handle(ctx.player().level())));
                r.playToClient(SuppressionBlastPayload.TYPE, SuppressionBlastPayload.CODEC, (p, ctx) -> {
                    if (Feature.SUPPRESSION.on()) ctx.enqueueWork(() -> Suppression.blast(p));
                });
                r.playToClient(acup.ntmarms.shock.ShockPayloads.Shock.TYPE, acup.ntmarms.shock.ShockPayloads.Shock.CODEC, (p, ctx) -> {
                    if (Feature.SHOCK.on()) ctx.enqueueWork(() -> acup.ntmarms.shock.client.ShockClient.shock(p));
                });
                r.playToClient(acup.ntmarms.hitmarker.HitMarkerPayload.TYPE, acup.ntmarms.hitmarker.HitMarkerPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> acup.ntmarms.hitmarker.client.HitMarkerClient.receive(p)));
                r.playToClient(GunHitPayload.TYPE, GunHitPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> GunHitClient.receive(p.burn())));
                r.playToClient(acup.ntmarms.fire.StickyFuelPayload.TYPE, acup.ntmarms.fire.StickyFuelPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> acup.ntmarms.fire.VoxelFire.stuck(p)));
                r.playToClient(acup.ntmarms.fire.FireLumpsPayload.TYPE, acup.ntmarms.fire.FireLumpsPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> acup.ntmarms.fire.VoxelFire.lumps(p)));
                r.playToClient(acup.ntmarms.ammo.RubberPayload.TYPE, acup.ntmarms.ammo.RubberPayload.CODEC, (p, ctx) -> {
                    if (Feature.RUBBER_SLUG.on()) ctx.enqueueWork(() -> acup.ntmarms.ammo.client.RubberClient.confuse(p));
                });
                r.playToClient(acup.ntmarms.ammo.RubberDownPayload.TYPE, acup.ntmarms.ammo.RubberDownPayload.CODEC, (p, ctx) -> {
                    if (Feature.PRONE.on()) ctx.enqueueWork(ProneClient::serverThrew);
                });
                r.playToClient(acup.ntmarms.gl54.PressLayoutsPayload.TYPE, acup.ntmarms.gl54.PressLayoutsPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> {
                            if (Feature.GL54.on()) acup.ntmarms.gl54.PressSync.receive(p);
                        }));
                acup.ntmarms.smoke.client.SmokeClientSetup.payloads(r);
                acup.ntmarms.gas.GasSetup.payloads(r, true);
                acup.ntmarms.gl54.frag.FragNet.payloads(r, true);
                r.playToClient(acup.ntmarms.gl54.Gl54CasePayload.TYPE, acup.ntmarms.gl54.Gl54CasePayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> {
                            if (Feature.GL54.on()) acup.ntmarms.gl54.Gl54CaseClient.receive(p);
                        }));
                r.playToClient(acup.ntmarms.ai.AiCellsPayload.TYPE, acup.ntmarms.ai.AiCellsPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> acup.ntmarms.ai.client.AiDebugClient.receive(p)));
                r.playToClient(acup.ntmarms.ai.AiBotsPayload.TYPE, acup.ntmarms.ai.AiBotsPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> acup.ntmarms.ai.client.AiBotsClient.receive(p)));
                r.playToClient(acup.ntmarms.ai.AiRoomsPayload.TYPE, acup.ntmarms.ai.AiRoomsPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> acup.ntmarms.ai.client.AiRoomsClient.receive(p)));
            } else {
                r.playToClient(ShotPayload.TYPE, ShotPayload.CODEC);
                r.playToClient(BulletStopPayload.TYPE,BulletStopPayload.CODEC);
                r.playToClient(ImpactHolePayload.TYPE,ImpactHolePayload.CODEC);
                r.playToClient(HelloPayload.TYPE, HelloPayload.CODEC);
                r.playToClient(ServerSettingsPayload.TYPE, ServerSettingsPayload.CODEC);
                r.playToClient(RowKeyPayload.TYPE, RowKeyPayload.CODEC);
                r.playToClient(RowSkinPayload.TYPE, RowSkinPayload.CODEC);
                r.playToClient(RowStackPayload.TYPE, RowStackPayload.CODEC);
                r.playToClient(ProneStandPayload.TYPE, ProneStandPayload.CODEC);
                r.playToClient(SuitHitPayload.TYPE, SuitHitPayload.CODEC);
                acup.ntmarms.gl54.frag.FragNet.payloads(r, false);
                r.playToClient(acup.ntmarms.gl54.Gl54CasePayload.TYPE, acup.ntmarms.gl54.Gl54CasePayload.CODEC);
                r.playToClient(acup.ntmarms.gl54.PressLayoutsPayload.TYPE, acup.ntmarms.gl54.PressLayoutsPayload.CODEC);
                r.playToClient(acup.ntmarms.water.WaterBlastPayload.TYPE, acup.ntmarms.water.WaterBlastPayload.CODEC);
                r.playToClient(SuppressionBlastPayload.TYPE, SuppressionBlastPayload.CODEC);
                r.playToClient(acup.ntmarms.shock.ShockPayloads.Shock.TYPE, acup.ntmarms.shock.ShockPayloads.Shock.CODEC);
                r.playToClient(acup.ntmarms.hitmarker.HitMarkerPayload.TYPE, acup.ntmarms.hitmarker.HitMarkerPayload.CODEC);
                r.playToClient(GunHitPayload.TYPE, GunHitPayload.CODEC);
                r.playToClient(acup.ntmarms.fire.StickyFuelPayload.TYPE, acup.ntmarms.fire.StickyFuelPayload.CODEC);
                r.playToClient(acup.ntmarms.fire.FireLumpsPayload.TYPE, acup.ntmarms.fire.FireLumpsPayload.CODEC);
                r.playToClient(acup.ntmarms.ammo.RubberPayload.TYPE, acup.ntmarms.ammo.RubberPayload.CODEC);
                r.playToClient(acup.ntmarms.ammo.RubberDownPayload.TYPE, acup.ntmarms.ammo.RubberDownPayload.CODEC);
                acup.ntmarms.smoke.SmokeNet.payloads(r);
                acup.ntmarms.gas.GasSetup.payloads(r, false);
                r.playToClient(acup.ntmarms.ai.AiCellsPayload.TYPE, acup.ntmarms.ai.AiCellsPayload.CODEC);
                r.playToClient(acup.ntmarms.ai.AiBotsPayload.TYPE, acup.ntmarms.ai.AiBotsPayload.CODEC);
                r.playToClient(acup.ntmarms.ai.AiRoomsPayload.TYPE, acup.ntmarms.ai.AiRoomsPayload.CODEC);
            }
            r.playToServer(acup.ntmarms.smoke.SmokePayloads.Resync.TYPE, acup.ntmarms.smoke.SmokePayloads.Resync.CODEC, (p, ctx) -> {
                if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) ctx.enqueueWork(() -> acup.ntmarms.smoke.SmokeNet.resync(sp, p));
            });
            r.playToServer(RowTurnPayload.TYPE, RowTurnPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (Feature.ROWS.on() && ctx.player() instanceof net.minecraft.server.level.ServerPlayer player) RowKeeper.key(player);
            }));
            r.playToServer(AmmoSelectPayload.TYPE, AmmoSelectPayload.CODEC, (p, ctx) -> {
                if (Feature.AMMO_CHOICE.on() && ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp && !acup.ntmarms.SpectatorGuns.blocks(sp)
                        && ClientHits.allow(sp, acup.ntmarms.guard.Floods.What.SELECT)) AmmoLock.select(sp, p.config());
            });
            r.playToServer(acup.ntmarms.gl54.Gl54SelectPayload.TYPE, acup.ntmarms.gl54.Gl54SelectPayload.CODEC, (p, ctx) -> {
                if (Feature.GL54.on() && ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp && !acup.ntmarms.SpectatorGuns.blocks(sp)
                        && ClientHits.allow(sp, acup.ntmarms.guard.Floods.What.SELECT))
                    ctx.enqueueWork(() -> acup.ntmarms.gl54.GrenadeMagazine.select(sp, p.contents()));
            });
            r.playToServer(acup.ntmarms.gl54.Gl54OffsetPayload.TYPE, acup.ntmarms.gl54.Gl54OffsetPayload.CODEC, (p, ctx) -> {
                if (Feature.GL54.on() && ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp && !acup.ntmarms.SpectatorGuns.blocks(sp))
                    ctx.enqueueWork(() -> acup.ntmarms.gl54.Gl54Range.shift(sp, p.delta()));
            });
            r.playToServer(HitReportPayload.TYPE, HitReportPayload.CODEC, (p, ctx) -> {
                if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) ctx.enqueueWork(() -> ClientHits.receive(sp, p));
            });
            r.playToServer(ModelPosePayload.TYPE, ModelPosePayload.CODEC, (p, ctx) -> {
                if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) ModelHits.receive(sp, p);
            });
            r.playToServer(ModelMeshPayload.TYPE, ModelMeshPayload.CODEC, (p, ctx) -> {
                if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) p.take(sp.getUUID());
            });
            r.playToServer(acup.ntmarms.settings.SettingChangePayload.TYPE, acup.ntmarms.settings.SettingChangePayload.CODEC, (p, ctx) -> {
                if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) ctx.enqueueWork(() -> acup.ntmarms.settings.SettingChangePayload.handle(sp, p));
            });
            r.playToServer(TestLogPayload.TYPE, TestLogPayload.CODEC, (p, ctx) -> {
                if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) TestLogPayload.handle(sp, p);
            });
            r.playToServer(ProneCrawlPayload.TYPE, ProneCrawlPayload.CODEC, (p, ctx) -> {
                if (Feature.PRONE.on() && ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) ctx.enqueueWork(() -> Prone.receive(sp, p.crawl()));
            });
            r.playToServer(AmmoLockPayload.TYPE, AmmoLockPayload.CODEC, (p, ctx) -> {
                if (Feature.AMMO_CHOICE.on() && ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp && !acup.ntmarms.SpectatorGuns.blocks(sp)
                        && ClientHits.allow(sp, acup.ntmarms.guard.Floods.What.SELECT)) AmmoLock.toggle(sp);
            });
        });
    }
}
