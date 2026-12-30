package acup.gunfeel;

import acup.gunfeel.compat.Compat;
import acup.gunfeel.compat.CompatClient;
import acup.gunfeel.compat.Feature;
import acup.gunfeel.compat.HelloPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// 1.21.1-de's copy of the shared GunFeelMod (echo): the same, less what the node does not build yet. A line marked //~
// waits for its class: the part that ports it takes the mark off in its commit (the node's compiler says which). When
// none is left, this copy goes and the shared file is built. Otherwise 1.21.1's own: FMLEnvironment.production, the
// client's reload listener (RegisterClientReloadListenersEvent), a handler with every playToClient (toClient and the
// list after it), no ModelDebugRender (the node has no pipelines of its own: delta).
// Client: recoil, gun position, HUD, arms, tracers. Server (and single player): hold-to-aim, bullet speed and hits.
@Mod("ntmgunfeel")
public final class GunFeelMod {
    // Systems that do not fit an untested NTM are off (acup.gunfeel.compat): their listeners check Feature.on()

    private static <T extends net.minecraft.network.protocol.common.custom.CustomPacketPayload> void toClient(PayloadRegistrar r,
            java.util.Set<net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<?>> done,
            net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<T> type,
            net.minecraft.network.codec.StreamCodec<? super net.minecraft.network.RegistryFriendlyByteBuf, T> codec,
            net.neoforged.neoforge.network.handling.IPayloadHandler<T> handler) {
        done.add(type);
        r.playToClient(type, codec, handler);
    }

    public GunFeelMod(IEventBus modBus, Dist dist, ModContainer container) {
        Compat.setModVersion(container.getModInfo().getVersion().toString());
        DebugLog.setup(!net.neoforged.fml.loading.FMLEnvironment.production);
        // the settings, before anything reads one; a developer's game goes by the older files too (GameSettings)
        acup.gunfeel.settings.SettingsServer.start(!net.neoforged.fml.loading.FMLEnvironment.production, dist.isClient());
        if (dist.isClient()) acup.gunfeel.settings.client.SettingsClient.init(container);
        // the one line of the mod's in the game's log at start (a logger of its own, past DebugLog's)
        org.slf4j.LoggerFactory.getLogger("NTM Reimagined Arms").info("NTM Reimagined Arms {}: its own log in {}", Compat.modVersion(), DebugLog.FILE);
        if (!Compat.inRange()) {
            DebugLog.LOGGER.warn("NTM {} is not tested with NTM Reimagined Arms {} (tested: {}); systems off: {}",
                    Compat.hbmVersion(), Compat.modVersion(), Compat.tested(), Compat.offList());
        }
        // the GL-54 grenade launcher, the mod's first item of its own
        if (Feature.GL54.on()) {
            acup.gunfeel.gl54.Gl54Items.register(modBus);
            if (dist.isClient()) acup.gunfeel.gl54.Gl54Client.init(modBus);
        }
        if (Feature.SCOPES.on() && dist.isClient()) acup.gunfeel.scope.ScopeCamera.init(modBus);
        if (Feature.MORE_GUNS.on()) {
            acup.gunfeel.moreguns.OwnGuns.register(modBus);
            if (dist.isClient()) acup.gunfeel.moreguns.OwnGunsClient.init(modBus);
        }
        acup.gunfeel.gas.GasSetup.init(modBus, dist);
        // the hit marker and the damage indicator round the crosshair
        if (dist.isClient()) acup.gunfeel.hitmarker.client.HitMarkerClient.init(modBus);
        if (dist.isClient()) NtmRenderFixes.register(modBus);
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
        // the 12 gauge electroshock shell
        if (Feature.SHOCK.on()) {
            acup.gunfeel.shock.ShockAmmo.register(modBus);
            if (dist.isClient()) acup.gunfeel.shock.client.ShockClient.init(modBus);
        }
        // the mod's other rounds for NTM's guns: the 12 gauge rubber slug, the Duplex 5.56 and 7.62, the nuclear .50
        if (Feature.RUBBER_SLUG.on()) {
            acup.gunfeel.ammo.RubberSlug.register(modBus);
            if (dist.isClient()) acup.gunfeel.ammo.client.RubberClient.init();
        }
        if (Feature.DUPLEX.on()) acup.gunfeel.ammo.Duplex.register(modBus);
        if (Feature.NUCLEAR_BMG50.on()) acup.gunfeel.ammo.NuclearBmg.register(modBus);
        if (Feature.UNIVERSAL_BAG.on()) UniversalBag.register(modBus);
        // Mister Topaz's and the Fritz turret's flame falls as the hand flamer's
        if (Feature.FLAMER_ARC.on()) acup.gunfeel.ammo.FlamerGravity.register(modBus);
        // a flamethrower's napalm and balefire stick to what they hit and keep it burning (StickyFuel)
        // NTM's lingering fires go out when what they burn on is broken (FireSupport)
        if (Feature.NTM_FIRE.on()) acup.gunfeel.fire.FireSupport.register();
        if (Feature.STICKY_FUEL.on()) {
            acup.gunfeel.fire.StickyFuel.register();
            acup.gunfeel.fire.FireLumps.register();
        }
        if (Feature.OVERHEAT.on() && dist.isClient()) acup.gunfeel.heat.client.OverheatClient.init();
        GunWeight.register();
        acup.gunfeel.ai.AiPose.register(modBus);
        BalanceRecipes.register(modBus);
        GunMechanismRecipes.register(modBus);
        acup.gunfeel.moreguns.MoreGuns.register(modBus);
        acup.gunfeel.compat.SystemCondition.register(modBus);
        // the items of the systems that are off: they stay in the world, doing nothing
        acup.gunfeel.compat.StandIns.register(modBus);
        if (dist.isClient()) acup.gunfeel.compat.StandInLooks.register(modBus);
        if (!dist.isClient()) ServerModelShapes.start();
        if (dist.isClient()) {
            modBus.addListener(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent.class,
                    e -> e.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> ResourceReload.loaded()));
            CompatClient.init();
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent.class, GunWeight::tooltip);
            BalanceTips.register();
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent.class, TurretHits::tooltip);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ComputeFovModifierEvent.class, GunWeight::fov);
            ServerSettingsClient.init();
            // the balance's gun lines on this side's receivers too, by the server's setting while connected to one
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class,
                    e -> {
                        if (Feature.BALANCE.on()) BalanceGuns.sync();
                    });
            GunFeel.init();
            HoleRender.register(modBus);
            CasingInstances.register(modBus);
            RibbonPasses.register(modBus);
            HoleDepths.register(modBus);
            CloudsOver.register(modBus);
            acup.gunfeel.smoke.client.SmokeLights.register();
            ArmorInstances.register(modBus);
            if (Feature.AMMO_CHOICE.on()) AmmoLockKey.register(modBus);
            if (Feature.PRONE.on()) ProneClient.registerClient(modBus);
            acup.gunfeel.smoke.client.SmokeClientSetup.init(modBus);
            acup.gunfeel.fire.VoxelFire.init(modBus);
            acup.gunfeel.ai.client.AiDebugClient.init();
            if (Feature.MOB_AI.on()) acup.gunfeel.ai.client.AiVoiceClient.init();
            if (Feature.SUPPRESSION.on()) Suppression.init(modBus);
            // the colours of the small nuclear blasts' clouds (MiniNukeCloud)
            if (Feature.MINI_NUKE_CLOUD.on()) acup.gunfeel.nuke.MiniNukeCloud.registerPalettes();
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                    net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class, e -> GunHitClient.clear());
        }
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.RegisterCommandsEvent.class,
                e -> {
                    acup.gunfeel.smoke.SmokeCommand.register(e.getDispatcher());
                    acup.gunfeel.ai.AiCommand.register(e.getDispatcher());
                    acup.gunfeel.ai.imitation.ImitationCommand.register(e.getDispatcher());
                });
        // a vanilla blast (TNT, a creeper, a bed) near players: their suppression scale (NTM's: MixinSuppressionBlast)
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate.class,
                e -> {
                    if (Feature.SUPPRESSION.on()) SuppressionServer.blast(e.getLevel(), e.getExplosion());
                });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class,
                e -> {
                    if (Feature.BULLETS.on()) BulletServer.tick();
                    ServerSettingsPayload.tick(e.getServer());
                    acup.gunfeel.settings.SettingsServer.tick(e.getServer());
                    if (Feature.BALANCE.on()) BalanceGuns.sync();
                    acup.gunfeel.ai.imitation.Imitation.tick(e.getServer());
                });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.LevelTickEvent.Post.class,
                e -> {
                    ModelHits.tick(e.getLevel());
                    if (e.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
                        ClientHits.remember(level);
                        acup.gunfeel.smoke.SmokeClouds.serverTick(level);
                        acup.gunfeel.ai.TacticalMap.tickLevel(level);
                        acup.gunfeel.ai.AiTerrain.tickLevel(level);
                        acup.gunfeel.ai.AiBots.tick(level);
                        acup.gunfeel.ai.AiDebug.tick(level);
                        acup.gunfeel.ai.imitation.FightRecorder.tick(level);
                    }
                });
        acup.gunfeel.ai.AiEvents.register();
        if (Feature.MOB_AI.on()) acup.gunfeel.ai.AiGunClock.register();
        acup.gunfeel.ai.AiUnderFire.init();
        HeadDamage.register();
        acup.gunfeel.hitmarker.HitMarkers.register();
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
                    acup.gunfeel.settings.SettingsServer.started();
                    acup.gunfeel.ai.imitation.Imitation.started(e.getServer());
                });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStoppingEvent.class,
                e -> acup.gunfeel.ai.imitation.Imitation.stopping());
        // the AI's tactical map: what it copied of a chunk goes with the chunk, comes back with it
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.ChunkEvent.Load.class,
                e -> acup.gunfeel.ai.AiEvents.chunk(e.getLevel(), e.getChunk(), true));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.ChunkEvent.Unload.class,
                e -> acup.gunfeel.ai.AiEvents.chunk(e.getLevel(), e.getChunk(), false));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStoppedEvent.class,
                e -> {
                    acup.gunfeel.ai.TacticalMap.forgetAll();
                    acup.gunfeel.ai.AiTerrain.forgetAll();
                    ClientHitsBase.SIGHT.clear();
                });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.ChunkWatchEvent.Sent.class,
                acup.gunfeel.smoke.SmokeNet::watched);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.ChunkWatchEvent.UnWatch.class,
                acup.gunfeel.smoke.SmokeNet::unwatched);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.LevelEvent.Unload.class,
                e -> {
                    if (e.getLevel() instanceof net.minecraft.world.level.Level level) acup.gunfeel.smoke.SmokeClouds.forget(level);
                    if (e.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
                        acup.gunfeel.ai.TacticalMap.forget(level);
                        acup.gunfeel.ai.AiTerrain.forget(level);
                        acup.gunfeel.ai.AiBots.forget(level);
                        acup.gunfeel.ai.AiSquads.forget(level);
                        acup.gunfeel.ai.AiGrenades.forget(level);
                        acup.gunfeel.ai.AiEntry.forget(level);
                        acup.gunfeel.ai.AiClearing.forget(level);
                        acup.gunfeel.ai.AiSupply.forget(level);
                    }
                });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.class,
                e -> {
                    acup.gunfeel.smoke.SmokeNet.forget(e.getEntity().getUUID());
                    acup.gunfeel.ai.AiDebug.forget(e.getEntity().getUUID());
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
                        acup.gunfeel.settings.SettingsServer.join(sp);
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
            // 1.21.1 takes a handler with every playToClient: the client's are below, a payload the client does not
            // handle yet (or the server's) is registered after with none that does anything
            java.util.Set<net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<?>> done = new java.util.HashSet<>();
            if (dist.isClient()) {
                toClient(r, done, ShotPayload.TYPE, ShotPayload.CODEC, (p, ctx) -> {
                    if (Feature.TRACERS.on()) Tracers.handle(p, ctx);
                    else HitReports.untracked(p);
                });
                toClient(r, done, BulletStopPayload.TYPE,BulletStopPayload.CODEC,(p,ctx)->ctx.enqueueWork(()->Tracers.stop(p)));
                toClient(r, done, HelloPayload.TYPE, HelloPayload.CODEC, (p, ctx) -> CompatClient.hello(p));
                toClient(r, done, ImpactHolePayload.TYPE,ImpactHolePayload.CODEC,(p,ctx)->{
                    if(Feature.TRACERS.on())ctx.enqueueWork(()->Tracers.impact(p));
                });
                toClient(r, done, ServerSettingsPayload.TYPE, ServerSettingsPayload.CODEC, (p, ctx) -> ServerSettingsClient.receive(p));
                toClient(r, done, ProneStandPayload.TYPE, ProneStandPayload.CODEC, (p, ctx) -> {
                    if (Feature.PRONE.on()) ctx.enqueueWork(ProneClient::serverStood);
                });
                toClient(r, done, acup.gunfeel.water.WaterBlastPayload.TYPE, acup.gunfeel.water.WaterBlastPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> p.handle(ctx.player().level())));
                toClient(r, done, RowKeyPayload.TYPE, RowKeyPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> RowSkins.open(p.key())));
                toClient(r, done, RowSkinPayload.TYPE, RowSkinPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> RowSkins.show(p)));
                toClient(r, done, RowStackPayload.TYPE, RowStackPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> RowLayer.receive(p)));
                toClient(r, done, SuppressionBlastPayload.TYPE, SuppressionBlastPayload.CODEC, (p, ctx) -> {
                    if (Feature.SUPPRESSION.on()) ctx.enqueueWork(() -> Suppression.blast(p));
                });
                toClient(r, done, acup.gunfeel.shock.ShockPayloads.Shock.TYPE, acup.gunfeel.shock.ShockPayloads.Shock.CODEC, (p, ctx) -> {
                    if (Feature.SHOCK.on()) ctx.enqueueWork(() -> acup.gunfeel.shock.client.ShockClient.shock(p));
                });
                toClient(r, done, acup.gunfeel.hitmarker.HitMarkerPayload.TYPE, acup.gunfeel.hitmarker.HitMarkerPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> acup.gunfeel.hitmarker.client.HitMarkerClient.receive(p)));
                toClient(r, done, SuitHitPayload.TYPE, SuitHitPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> SuitShock.told(ctx.player(), p)));
                toClient(r, done, GunHitPayload.TYPE, GunHitPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> GunHitClient.receive(p.burn())));
                toClient(r, done, acup.gunfeel.fire.StickyFuelPayload.TYPE, acup.gunfeel.fire.StickyFuelPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> acup.gunfeel.fire.VoxelFire.stuck(p)));
                toClient(r, done, acup.gunfeel.fire.FireLumpsPayload.TYPE, acup.gunfeel.fire.FireLumpsPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> acup.gunfeel.fire.VoxelFire.lumps(p)));
                toClient(r, done, acup.gunfeel.ammo.RubberPayload.TYPE, acup.gunfeel.ammo.RubberPayload.CODEC, (p, ctx) -> {
                    if (Feature.RUBBER_SLUG.on()) ctx.enqueueWork(() -> acup.gunfeel.ammo.client.RubberClient.confuse(p));
                });
                toClient(r, done, acup.gunfeel.ammo.RubberDownPayload.TYPE, acup.gunfeel.ammo.RubberDownPayload.CODEC, (p, ctx) -> {
                    if (Feature.PRONE.on()) ctx.enqueueWork(ProneClient::serverThrew);
                });
                toClient(r, done, acup.gunfeel.gl54.PressLayoutsPayload.TYPE, acup.gunfeel.gl54.PressLayoutsPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> {
                            if (Feature.GL54.on()) acup.gunfeel.gl54.PressSync.receive(p);
                        }));
                acup.gunfeel.smoke.client.SmokeClientSetup.payloads(r);
                acup.gunfeel.gas.GasSetup.payloads(r, true);
                acup.gunfeel.gl54.frag.FragNet.payloads(r, true);
                toClient(r, done, acup.gunfeel.gl54.Gl54CasePayload.TYPE, acup.gunfeel.gl54.Gl54CasePayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> {
                            if (Feature.GL54.on()) acup.gunfeel.gl54.Gl54CaseClient.receive(p);
                        }));
                toClient(r, done, acup.gunfeel.ai.AiCellsPayload.TYPE, acup.gunfeel.ai.AiCellsPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> acup.gunfeel.ai.client.AiDebugClient.receive(p)));
                toClient(r, done, acup.gunfeel.ai.AiBotsPayload.TYPE, acup.gunfeel.ai.AiBotsPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> acup.gunfeel.ai.client.AiBotsClient.receive(p)));
                toClient(r, done, acup.gunfeel.ai.AiRoomsPayload.TYPE, acup.gunfeel.ai.AiRoomsPayload.CODEC,
                        (p, ctx) -> ctx.enqueueWork(() -> acup.gunfeel.ai.client.AiRoomsClient.receive(p)));
            }
            if (done.add(ShotPayload.TYPE)) r.playToClient(ShotPayload.TYPE, ShotPayload.CODEC, (p, ctx) -> { });
            if (done.add(BulletStopPayload.TYPE)) r.playToClient(BulletStopPayload.TYPE, BulletStopPayload.CODEC, (p, ctx) -> { });
            if (done.add(ImpactHolePayload.TYPE)) r.playToClient(ImpactHolePayload.TYPE, ImpactHolePayload.CODEC, (p, ctx) -> { });
            if (done.add(HelloPayload.TYPE)) r.playToClient(HelloPayload.TYPE, HelloPayload.CODEC, (p, ctx) -> { });
            if (done.add(ServerSettingsPayload.TYPE)) r.playToClient(ServerSettingsPayload.TYPE, ServerSettingsPayload.CODEC, (p, ctx) -> { });
            if (done.add(ProneStandPayload.TYPE)) r.playToClient(ProneStandPayload.TYPE, ProneStandPayload.CODEC, (p, ctx) -> { });
            if (!dist.isClient()) acup.gunfeel.gl54.frag.FragNet.payloads(r, false);
            if (done.add(acup.gunfeel.gl54.Gl54CasePayload.TYPE)) r.playToClient(acup.gunfeel.gl54.Gl54CasePayload.TYPE, acup.gunfeel.gl54.Gl54CasePayload.CODEC, (p, ctx) -> { });
            if (done.add(acup.gunfeel.gl54.PressLayoutsPayload.TYPE)) r.playToClient(acup.gunfeel.gl54.PressLayoutsPayload.TYPE, acup.gunfeel.gl54.PressLayoutsPayload.CODEC, (p, ctx) -> { });
            if (done.add(acup.gunfeel.water.WaterBlastPayload.TYPE)) r.playToClient(acup.gunfeel.water.WaterBlastPayload.TYPE, acup.gunfeel.water.WaterBlastPayload.CODEC, (p, ctx) -> { });
            if (done.add(RowKeyPayload.TYPE)) r.playToClient(RowKeyPayload.TYPE, RowKeyPayload.CODEC, (p, ctx) -> { });
            if (done.add(RowSkinPayload.TYPE)) r.playToClient(RowSkinPayload.TYPE, RowSkinPayload.CODEC, (p, ctx) -> { });
            if (done.add(RowStackPayload.TYPE)) r.playToClient(RowStackPayload.TYPE, RowStackPayload.CODEC, (p, ctx) -> { });
            if (done.add(SuppressionBlastPayload.TYPE)) r.playToClient(SuppressionBlastPayload.TYPE, SuppressionBlastPayload.CODEC, (p, ctx) -> { });
            if (done.add(acup.gunfeel.shock.ShockPayloads.Shock.TYPE)) r.playToClient(acup.gunfeel.shock.ShockPayloads.Shock.TYPE, acup.gunfeel.shock.ShockPayloads.Shock.CODEC, (p, ctx) -> { });
            if (done.add(acup.gunfeel.hitmarker.HitMarkerPayload.TYPE)) r.playToClient(acup.gunfeel.hitmarker.HitMarkerPayload.TYPE, acup.gunfeel.hitmarker.HitMarkerPayload.CODEC, (p, ctx) -> { });
            if (done.add(SuitHitPayload.TYPE)) r.playToClient(SuitHitPayload.TYPE, SuitHitPayload.CODEC, (p, ctx) -> { });
            if (done.add(GunHitPayload.TYPE)) r.playToClient(GunHitPayload.TYPE, GunHitPayload.CODEC, (p, ctx) -> { });
            if (done.add(acup.gunfeel.fire.StickyFuelPayload.TYPE)) r.playToClient(acup.gunfeel.fire.StickyFuelPayload.TYPE, acup.gunfeel.fire.StickyFuelPayload.CODEC, (p, ctx) -> { });
            if (done.add(acup.gunfeel.fire.FireLumpsPayload.TYPE)) r.playToClient(acup.gunfeel.fire.FireLumpsPayload.TYPE, acup.gunfeel.fire.FireLumpsPayload.CODEC, (p, ctx) -> { });
            if (done.add(acup.gunfeel.ammo.RubberPayload.TYPE)) r.playToClient(acup.gunfeel.ammo.RubberPayload.TYPE, acup.gunfeel.ammo.RubberPayload.CODEC, (p, ctx) -> { });
            if (done.add(acup.gunfeel.ammo.RubberDownPayload.TYPE)) r.playToClient(acup.gunfeel.ammo.RubberDownPayload.TYPE, acup.gunfeel.ammo.RubberDownPayload.CODEC, (p, ctx) -> { });
            // with the client's SmokeClientSetup.payloads above: a dedicated server's channels the client lacks turn it away
            if (!dist.isClient()) acup.gunfeel.smoke.SmokeNet.payloads(r);
            if (!dist.isClient()) acup.gunfeel.gas.GasSetup.payloads(r, false);
            if (done.add(acup.gunfeel.ai.AiCellsPayload.TYPE)) r.playToClient(acup.gunfeel.ai.AiCellsPayload.TYPE, acup.gunfeel.ai.AiCellsPayload.CODEC, (p, ctx) -> { });
            if (done.add(acup.gunfeel.ai.AiBotsPayload.TYPE)) r.playToClient(acup.gunfeel.ai.AiBotsPayload.TYPE, acup.gunfeel.ai.AiBotsPayload.CODEC, (p, ctx) -> { });
            if (done.add(acup.gunfeel.ai.AiRoomsPayload.TYPE)) r.playToClient(acup.gunfeel.ai.AiRoomsPayload.TYPE, acup.gunfeel.ai.AiRoomsPayload.CODEC, (p, ctx) -> { });
            r.playToServer(acup.gunfeel.smoke.SmokePayloads.Resync.TYPE, acup.gunfeel.smoke.SmokePayloads.Resync.CODEC, (p, ctx) -> {
                if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) ctx.enqueueWork(() -> acup.gunfeel.smoke.SmokeNet.resync(sp, p));
            });
            r.playToServer(RowTurnPayload.TYPE, RowTurnPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (Feature.ROWS.on() && ctx.player() instanceof net.minecraft.server.level.ServerPlayer player) RowKeeper.key(player);
            }));
            r.playToServer(AmmoSelectPayload.TYPE, AmmoSelectPayload.CODEC, (p, ctx) -> {
                if (Feature.AMMO_CHOICE.on() && ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp && !acup.gunfeel.SpectatorGuns.blocks(sp)) AmmoLock.select(sp, p.config());
            });
            r.playToServer(acup.gunfeel.gl54.Gl54SelectPayload.TYPE, acup.gunfeel.gl54.Gl54SelectPayload.CODEC, (p, ctx) -> {
                if (Feature.GL54.on() && ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp && !acup.gunfeel.SpectatorGuns.blocks(sp))
                    ctx.enqueueWork(() -> acup.gunfeel.gl54.GrenadeMagazine.select(sp, p.contents()));
            });
            r.playToServer(acup.gunfeel.gl54.Gl54OffsetPayload.TYPE, acup.gunfeel.gl54.Gl54OffsetPayload.CODEC, (p, ctx) -> {
                if (Feature.GL54.on() && ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp && !acup.gunfeel.SpectatorGuns.blocks(sp))
                    ctx.enqueueWork(() -> acup.gunfeel.gl54.Gl54Range.shift(sp, p.delta()));
            });
            r.playToServer(HitReportPayload.TYPE, HitReportPayload.CODEC, (p, ctx) -> {
                if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) ctx.enqueueWork(() -> ClientHits.receive(sp, p));
            });
            r.playToServer(ModelPosePayload.TYPE, ModelPosePayload.CODEC, (p, ctx) -> {
                if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) ModelHits.receive(sp, p);
            });
            r.playToServer(ModelMeshPayload.TYPE, ModelMeshPayload.CODEC, (p, ctx) -> {
                if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) p.receive(sp.getUUID());
            });
            r.playToServer(acup.gunfeel.settings.SettingChangePayload.TYPE, acup.gunfeel.settings.SettingChangePayload.CODEC, (p, ctx) -> {
                if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) ctx.enqueueWork(() -> acup.gunfeel.settings.SettingChangePayload.handle(sp, p));
            });
            r.playToServer(TestLogPayload.TYPE, TestLogPayload.CODEC, (p, ctx) -> {
                if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) TestLogPayload.handle(sp, p);
            });
            r.playToServer(ProneCrawlPayload.TYPE, ProneCrawlPayload.CODEC, (p, ctx) -> {
                if (Feature.PRONE.on() && ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) ctx.enqueueWork(() -> Prone.receive(sp, p.crawl()));
            });
            r.playToServer(AmmoLockPayload.TYPE, AmmoLockPayload.CODEC, (p, ctx) -> {
                if (Feature.AMMO_CHOICE.on() && ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp && !acup.gunfeel.SpectatorGuns.blocks(sp)) AmmoLock.toggle(sp);
            });
        });
    }
}
