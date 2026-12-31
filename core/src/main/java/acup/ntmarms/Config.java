package acup.ntmarms;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import acup.ntmarms.settings.GameSettings;
import acup.ntmarms.settings.Setting;

// The player's side of the mod in numbers. A player changes what is in the settings' table (settings/SettingsTable, its
// file read again whenever it changes); everything else here is the mod's own: these defaults, and a gun's on top (Grips).
// config/ntmarms.properties, with every key, is a developer's, and of a version without the new settings
// (GameSettings).
public final class Config {
    public static final String FILE = "ntmarms.properties";
    public static boolean enabled = true;
    public static boolean tracers = true, bulletHoles = true;
    public static float tracerLength = 8F, tracerWidth = 0.02F, holeLife = 30F, holeSize = 0.28F, scorchSize = 0.9F;
    public static int holeMax = 500;
    public static int holeMaxMachines = 150;
    public static String quality = "high";
    public static float particleScale = 1F;
    // Hip-fire X position of the gun relative to NTM's: 1 = NTM default, 0 = screen centre.
    public static float hipX = 0.6F;
    public static String modelTilt = "";
    // Hip-fire Y position relative to NTM's (1 = unchanged).
    public static float hipY = 1.0F;
    public static float hipZ = 0.75F;
    public static String hipAnim = "";
    // Camera recoil: degrees per unit of NTM recoil, curve duration, roll shake.
    public static float cameraScale = 0.55F;
    public static float cameraTime = 1.0F;
    public static float cameraShake = 1.0F;
    // share of the camera's vertical kick that stays (the view ends higher), 0 = all of it comes back
    public static float cameraClimb = 0F;
    // degrees the view stays higher after each shot, on top of cameraClimb, for guns whose NTM recoil has no direction
    public static float cameraClimbDeg = 0F;
    // degrees the view stays to one side after each shot (the side wanders over a burst), and over how many shots of a
    // burst the staying parts grow to their full size
    public static float cameraDriftDeg = 0F, cameraClimbRamp = 0F;
    // recoil presets (RecoilPresets); cameraPreset empty = the same as kickPreset
    public static String kickPreset = "default", cameraPreset = "";
    // one movement of the preset replaced: a Spring "amount,attack,settle,bounce,delay,freq" or a curve "t:v t:v ...";
    // empty = the preset's
    public static String cameraPitch = "", cameraYaw = "", cameraRoll = "";
    public static String kickPitch = "", kickYaw = "", kickRoll = "", kickPosY = "", kickPosZ = "";
    // Gun model kick per shot, and how much of NTM's own RECOIL animation is kept.
    public static float modelKick = 1.0F;
    public static float adsRecoil = 0.7F;
    public static float modelRotate = 1.0F;
    public static float modelSpeed = 1.0F;
    public static float ntmRecoilAnim = 0.3F;
    // all recoil times this while lying down (the prone key, or crawling under a trapdoor), as TaCZ's crawl
    public static float proneRecoil = 0.5F;
    // the prone key held lies down while it is held; off: a press lies down, the next gets up
    public static boolean proneHold = false;
    public static boolean hideOffhand = true;
    // splashes, rings, foam and bubbles where a bullet meets water (acup.ntmarms.water, client effects)
    public static boolean waterSplash = true;
    public static boolean gunWeightTooltip = true;
    // rounds the water stopped, lying on the bottom (acup.ntmarms.water.SunkBullets): how many at most, how long
    public static int waterBodyMax = 400;
    public static float waterBodyLife = 30F;
    // size of the rounds in water (flying, sunk) on top of the size of NTM's casing of the round
    public static float waterBodyScale = 1F;
    public static boolean cornerHud = true;
    // the hit marker round the crosshair when your shot hurts someone, its sounds (HitMarkerClient)
    public static boolean hitMarker = true;
    // the arc round the crosshair towards where damage you take came from (HitMarkerClient)
    public static boolean damageIndicator = true;
    public static String ammoMenu = "steel";
    public static int ammoMenuColor = 0xFF8C1A;
    // Both-hands grip. Each arm runs from its hand back along a fixed direction (camera frame: +X left,
    // +Y up, +Z forward) until it reaches the depth armReach*; the directions follow how a modern
    // shooter's arms come into view (right arm back past the cheek, left arm up from below).
    // Thickness keeps a vanilla arm's 4:18 proportion to the arm's length, so a far hand gets a
    // proportionally thicker arm, the way an arm looks when it is closer to the eye.
    public static boolean arms = true;
    // what the player model wears on its arms (armour, NTM suits, other mods' layers) drawn on the arms holding a gun
    public static boolean armArmor = true;
    public static float armScale = 0.8F;
    public static float armMaxScale = 4.0F;
    public static float armRollRight = -5F;
    public static float armRollLeft = -55F;
    public static float[] armDirRight = {-0.21F, 0.13F, -1.09F};
    public static float[] armDirLeft = {0.29F, -0.53F, -0.95F};
    public static float armReachRight = -0.81F;
    public static float armReachLeft = 0.41F;
    // How much the arms turn with the gun when an animation (inspect, reload) turns it away from rest.
    public static float armFollow = 1.0F;
    // Support (left) hand roll while firing/cycling; the gun turns inside the loose hand.
    public static float armFollowSupport = 0.25F;
    // During animations the hands slide along the gun toward the stock instead of the arms stretching.
    public static boolean armSlide = true;
    public static boolean armPistolScale = true;
    public static float armSlideTo = 0.05F;
    public static float armStretch = 0.1F;
    public static float armInspectDrop = 1.0F;
    // Model part a hand moves with (a pump, a lever), by its name in the model; empty = the gun's body.
    public static String armPartRight = "";
    public static String armPartLeft = "";
    // NTM animation bus (an angle, like Maresleg's FLIP) during which the left hand lets go of the gun
    public static String armReleaseLeft = "";
    public static float[] armReleaseMove = {4F, 0F, 0F};
    // the same for the right hand; it stays where it was by default (Henry inspect: the gun spins away from it)
    public static String armReleaseRight = "";
    public static float[] armReleaseMoveRight = {0F, 0F, 0F};
    // left hand moves around the held part in an animation: "RELOAD 0:-90 240:90 ...; INSPECT ..."
    public static String armLeftKeys = "";
    // right hand carries something NTM animates (Old Classic's new shells): "<part> <bus> <grab ms> x,y,z"
    public static String armRightCarry = "";
    public static String armRightCarryKeys = "";
    public static String armLeftCarry = "";
    public static String armLeftCarryReload = "", armRightCarryReload = "";
    public static String armLeftCarryKeys = "";
    public static String armLeftPath = "", armRightPath = "";
    public static boolean armRightPathAimed = true, armLeftPathAimed = true;
    public static String armLeftAdjustments = "", armRightAdjustments = "";
    public static float armPathMinLength = 0F;
    public static String armPathTimes = "";
    public static float armInspectReleaseMs = -1F;
    public static boolean instantSwitch = true;
    public static boolean aimOnRightButton = true;
    public static boolean clickAim = true;
    public static boolean bulletFx = true;
    // loudness of bullet hit sounds, times the rule's volume; above 1 the sound is doubled up (Minecraft stops at 1)
    public static float hitVolume = 2F;
    // AI mobs' call-outs (AiVoice): heard or not, and how loud, times the game's Voice/Speech slider
    public static boolean aiVoice = true;
    public static float aiVoiceVolume = 1F;
    // AI mobs' legs on the run, past the pace vanilla's walk stops at (BotPoser.RUN_FROM): vanilla, tempo or stride
    // (BotPoser.tempo, BotPoser.stride; any other is vanilla)
    public static String botRunGait = "vanilla";
    public static final java.util.List<String> RUN_GAITS = java.util.List.of("vanilla", "tempo", "stride");
    // AI mobs' legs going aside and back (BotAnimatorBase.steer, BotGaits.everyWay): old, turned or aside (any other is
    // aside)
    public static String botStrafe = "old";
    public static final java.util.List<String> STRAFES = java.util.List.of("old", "turned", "aside");
    // suppression (Suppression): how much the screen darkens and the sounds go down for this player, 0 to 1, times the
    // server's
    public static float suppressionDarken = 1F, suppressionMuffle = 1F;
    // NTM's spent casings drawn at most (the nearest in the frame), -1 no limit, 0 none (CasingCull)
    public static int casingMax = 96;
    // the shock shell (ShockClient): how much the HUD glitches and shakes for this player, 0 to 1, times the server's
    // shockGlitch; never under the server's shockGlitchMin
    public static float shockGlitch = 1F;
    public static boolean holeCache = true;
    // NTM's spent casings drawn by the graphics card, one draw a part for all of them (CasingInstances)
    public static boolean casingInstances = true;
    // NTM's suits (T-51 and the rest ArmorWorldRenderer draws) drawn by the graphics card, a piece's mesh kept there (ArmorInstances)
    public static boolean armorInstances = true;
    // a new sound does not hold the frame while the sound thread is busy: its channel is taken in the sound thread's
    // turn (SoundNoWait)
    public static boolean soundNoWait = true;
    // NTM's own blocks drawn as their textures are: on NTM Decentralized Edition (1.21.1) the reinforced laminate's
    // models ask for the cutout layer, where its half-clear texture shows opaque. Read when the models are loaded. There
    // also see-through glass behind NTM's explosion smoke, hidden by the depth the smoke writes (the port's
    // MixinOitComposite), read every frame
    public static boolean ntmRenderFixes = true;
    // arm thickness before armScale, the same on every gun (Maresleg / Old Classic); 0 = grows with the arm's length
    public static float armBaseRight = 1.70F;
    public static float armBaseLeft = 3.02F;
    // thickness of an arm loading shells (armRightCarry / armLeftCarry), on top of armScale
    public static float armLoadScaleRight = 1F;
    public static float armLoadScaleLeft = 1F;
    public static float armInspectScale = 1F;
    // longest arm, in vanilla arms of its thickness (1 = never longer than the vanilla 4:12 arm); shorter arms are
    // cut, not squashed; 0 = the old way, stretched or squashed to reach armReach
    public static float armLength = 1.0F;
    // turn of an arm around its own axis while it loads shells, degrees; NaN = the same as armRollRight/Left
    public static float armLoadRollRight = Float.NaN;
    public static float armLoadRollLeft = Float.NaN;
    public static boolean armCarryKeepAngle = false;
    public static boolean armPathBlend = false;
    public static boolean armPathOwnSize = false;
    public static float armSwitchMs = 0F;
    public static boolean armSlideNearest = false;
    public static String armLeftHide = "", armRightHide = "";
    public static float armAroundTopDrop = 0F;
    public static float armAroundShift = 0F;
    public static float armCarryTurnRight = 0F;
    public static float armCarryTurnLeft = 0F;
    public static float armAroundShiftReload = Float.NaN;
    public static float armAroundTopDropReload = Float.NaN;
    // width of NTM's muzzle smoke, 1 = as NTM draws it (SPAS-12's is 3x as wide as Maresleg's)
    public static float smokeWidth = 1F;
    // the gun bobbing in step with walking and turned to the side while sprinting (WalkSprint), 0 = off (NTM's own bob)
    public static float walkSway = 1F;
    public static float sprintPose = 1F;
    // a pistol or a revolver held from the hip and aimed by the reference measurements (PistolHold), 0 = off (NTM's
    // hold, hipX/Y/Z)
    public static float pistolHold = 1F;
    // a pistol or a revolver aimed as far along the eye's line as the reference measurements show it (PistolHold.aim),
    // 0 = off (NTM's aimed place)
    public static float aimHold = 1F;
    public static float armScaleRight = 1F;
    public static float armScaleLeft = 1F;
    public static float armAimScaleRight = 0F;
    public static float armAimScaleLeft = 0F;
    // smoke clouds (acup.ntmarms.smoke): how the volume is drawn, how many of the nearest clouds and how far
    public static String smokeQuality = "high";
    public static int smokeMaxClouds = 8;
    public static float smokeDistance = 128F;
    // NTM's fire drawn as this mod's cubes (acup.ntmarms.fire.VoxelFire), the player's switch: off = NTM's own flames
    public static boolean voxelFire = true;

    private static final String HEADER = """
            NTM Arms. Saved values are re-read while the game runs.
            tracers: thin tracers in the NTM bullet's colours instead of NTM's wide ribbon (needs the mod on the server)
            tracerLength, tracerWidth: tracer length and half width, blocks
            bulletHoles: holes where bullets hit blocks; holeLife seconds, holeMax hits' holes at most on blocks, holeMaxMachines on NTM
              machines and doors (oldest first; one hit there leaves a piece per part, heavier to draw), holeSize blocks;
              scorchSize: the soot mark of explosive / incendiary bullets instead of a hole, blocks
              holes are cut to the hitbox and to the block's visible pixels; blocks drawn without a block model
              (machines) get none; "hole" lines in ntmarms-bullets.txt choose per block (glass: hitbox only)
            quality: minimal, low, medium, high or realism: how much holes, particles, casings, water, smoke and fire cost;
              sets holeMax, holeMaxMachines, holeLife, particleScale and more at once; smoke hides as much at every step;
              realism is high with bullet holes that stay 2.5 minutes, not 30 seconds, and five times as many of them;
              a key changed here by hand keeps its value
            particleScale: share of the particles of bullet hits, 1 = as the rules say
            hipX: gun X position in hip fire, 1 = NTM default; with pistolHold, a pistol moves from its measured hip place
              by this value relative to its own default (0 = screen centre)
            modelTilt: "pitch,yaw,roll" degrees, the gun turned around its hip-fire position (none when aimed), empty = none
            hipY: gun Y position in hip fire, 1 = NTM default; with pistolHold, 0 = screen centre
            hipZ: gun distance in hip fire, 1 = NTM default, less = closer and bigger; with pistolHold, less = closer
            hipAnim: "INSPECT 0..2800 0.6,1,0.75; RELOAD 700..1300 ,,0.6" = hipX, hipY and hipZ in these ms of an NTM
              animation (one left empty stays as always); the way there and the way back, 250 ms each, are within
              them: -250..700 is there from the animation's start
            cameraScale: camera kick, degrees per unit of NTM recoil (0.55: lever shotgun ~5.5 deg)
            cameraTime: duration of the camera kick, 1 = as the preset
            cameraShake: camera roll shake on each shot, 0 = off
            cameraClimb: share of the camera's vertical kick that stays, 0..1: 0 = the view always comes back, 0.5 = it
              ends half a kick higher and the player pulls the mouse down
            cameraClimbDeg: degrees the view stays higher after each shot, always up (times adsRecoil when aiming),
              on top of cameraClimb; for guns whose recoil goes up and down at random
            cameraDriftDeg: degrees the view stays to one side after each shot (times adsRecoil when aiming); the side
              wanders over a burst: a few shots one way, then it may turn
            cameraClimbRamp: shots of a burst over which cameraClimb, cameraClimbDeg and cameraDriftDeg grow to their
              full size, 0 = full from the first shot
            kickPreset: recoil preset of the gun model kick (ntmarms-recoil.properties in the jar, your own in
              config/ntmarms-recoil.properties): default, pistol, revolver, smg, assault, rifle, lever, shotgun,
              sniper, mg, launcher; cameraPreset: the same for the camera, empty = as kickPreset
            cameraPitch, cameraYaw, cameraRoll: one camera movement instead of the preset's, empty = the preset's:
              "amount,attack,settle,bounce,delay,freq" (a push and a spring: rises to amount in attack seconds after
              delay, settles in settle seconds, swings back past zero by bounce x amount, or at freq Hz when freq > 0)
              or a curve "t:v t:v ..." (seconds:value); pitch and yaw amount 1 = NTM recoil x cameraScale, roll in
              degrees (times cameraShake)
            kickPitch, kickYaw, kickRoll, kickPosY, kickPosZ: one gun model movement instead of the preset's, same
              formats: muzzle up, sideways and roll in degrees, up and back in 1/16 gun-length units
            modelKick: strength of the gun model kick, 0 = off
            adsRecoil: multiplier of all recoil movements while aiming, 0..1; camera still respects the server minimum
            modelRotate: share of the rotation in the model kick (muzzle up, yaw, roll)
            modelSpeed: playback speed of the model kick, higher = shorter
            ntmRecoilAnim: share of NTM's own recoil animation kept, 1 = unchanged
            proneRecoil: multiplier of all recoil movements while lying down (the prone key, X; or crawling under a
              trapdoor), 0..1, 1 = off; with power armor both count, on a server with cameraScaleMin together no lower
              than 0.5
            proneHold: the prone key lies down while it is held; false = a press lies down and the next one gets up
            hideOffhand: hide the off-hand item while holding an NTM gun
            waterSplash: splashes, rings, foam and bubbles where a bullet meets water
            gunWeightTooltip: a gun's tooltip names its weight class (light, medium, heavy, super-heavy) and how much
              it slows its carrier
            waterBodyMax: rounds stopped by water that sink and lie on the bottom, at most; 0 = none
            waterBodyLife: seconds such a round lies on the bottom
            waterBodyScale: size of the rounds seen in water, 1 = matched to the casings NTM drops, 0.25..4
            cornerHud: TaCZ-style ammo counter in the bottom-right corner instead of NTM's
            hitMarker: a mark round the crosshair and a quiet sound when your shot hurts someone (red on the head,
              a bell on a kill)
            damageIndicator: an arc round the crosshair towards where damage you take came from
            ammoMenu: look of the ammo menu (hold Y): steel, petals, bubbles, ntm, glass, arc
            ammoMenuColor: accent colour of the ammo menu, hex RRGGBB
            arms: draw the player's arms holding the gun with both hands; their model follows the skin,
              slim arms share the classic arms' settings and move one pixel toward their inner side
            armArmor: draw on those arms what the player model wears on its arms in third person (armour sleeves with
              their dye, trims and glint, NTM's suits, other mods' layers), cut and sized with the arm
            armScale: arm thickness on top of the automatic one, 1 = vanilla arm proportions
            armMaxScale: upper limit of the automatic thickness
            armBaseRight, armBaseLeft: arm thickness before armScale, the same on every gun (as on Maresleg); 0 = automatic (grows with the arm's length)
            armLength: arm length in vanilla arms of its thickness (1 = the whole vanilla arm, never cut or stretched, like TaCZ); 0 = stretched/squashed to armReach
            armLoadScaleRight, armLoadScaleLeft: thickness of each arm while it loads shells into the gun, on top of armScale, 1 = unchanged
            armInspectScale: the same for an arm away from its grip while the gun is looked over, on top of armLoadScaleRight/Left, 1 = as in a reload
            armPistolScale: a pistol held by pistolHold gets each arm as much thicker as its hand is farther from the eye and thinner as it shows more of its edge, so both hands look the same size on every pistol, from the hip and aimed; off = the arm thickness of the other guns
            armLoadRollRight, armLoadRollLeft: turn of each arm around its own axis while it loads shells, degrees, NaN = armRollRight/Left
            armAroundTopDrop: while armLeftKeys holds the left hand over the part (90), lower it toward the part by this many arm pixels; none at the side
            armAroundShift: while armLeftKeys moves the left hand round a part, move it left (out of the part) by this many arm pixels; none under the part (-90)
            armAroundShiftReload, armAroundTopDropReload: the same during reloads, NaN = armAroundShift / armAroundTopDrop
            armCarryTurnRight, armCarryTurnLeft: while a hand carries a shell, turn the arm around that point about the shell's long axis, degrees, + = the shoulder end to the right
            armLeftHide / armRightHide: "RELOAD 0-650; RELOAD_END 0-700" = the hand is not drawn in these ms of an animation (Henry: while the gun is down)
            armSlideNearest: a hand sliding along the gun (armSlide) stops at the reachable point nearest its grip, stepping along the gun (Henry)
            armSwitchMs: when an animation starts or ends the arm goes from where it was over this many ms (NTM shows an animation ~50 ms in), 0 = off
            armPathBlend: near the grip a hand on its path (armLeftPath/armRightPath) turns smoothly into its usual hold
            armPathOwnSize: a hand on its path stays the size it has on its grip (times armLoadScaleRight/Left) instead of being sized anew at each point
            armCarryKeepAngle: a carrying hand keeps the arm exactly as it holds the gun and only moves it (Sexy: the bottle)
            smokeWidth: width of the muzzle smoke, 1 = as NTM draws it
            walkSway: the gun bobs in step with the player's steps instead of NTM's own bob and sways a little while standing, 1 = as measured (the default), 0 = off (NTM's)
            sprintPose: while sprinting the muzzle is raised and turned to the left, the gun swinging with the run, 1 = as measured (the default), 0 = off;
              aiming, a reload or a shot bring it back
            pistolHold: a pistol or a revolver is held from the hip a little right of the middle, lower and farther ahead,
              pointing ahead, and comes up to its sights on a smooth curve, 1 = as measured, 0 = off (NTM's hold);
              hipX, hipY and hipZ move its measured hip place relative to this gun's default
            aimHold: a pistol or a revolver is aimed farther along the line of its sights, as small on the screen as the
              measured pistols are, its sights staying on the middle of the screen, 1 = as measured, 0 = off (NTM's aimed place);
              not for a gun with a scope, nor for long guns
            armScaleRight, armScaleLeft: thickness of each arm holding the gun on top of armScale (not while carrying shells), 1 = unchanged
            armAimScaleRight, armAimScaleLeft: thickness of each arm holding the gun when aimed, in place of armScaleRight/Left; it goes over from one to the other as the gun comes up to the sights; 0 = the same as armScaleRight/Left
            smokeQuality: how smoke clouds (the GL-54's smoke and gas grenades, the operator command /gunsmoke) are drawn; goes by quality
              unless set by hand: minimal, low, medium or high, the volume at a fifth, a quarter, a third or half of the
              screen's resolution, with more steps along each ray the higher it is; slices: stacks of translucent layers
              (with an Iris shader pack drawn as low instead). Each hides what is behind the smoke as well as the others
            smokeMaxClouds: the nearest clouds drawn as a volume, 1..16; the others are drawn as slices
            smokeDistance: clouds farther than this many blocks are drawn as slices
            armRollRight, armRollLeft: turn of each arm around its own axis, degrees
            armDirRight, armDirLeft: direction from the hand to the shoulder: x (+ left), y (+ up), z (+ forward)
            armReachRight, armReachLeft: the arm goes back until this distance in front of the eye (- = behind); only for automatic thickness (armBase 0) or armLength 0
            armFollow: how much the arms roll with the gun in animations (inspect etc.), 0 = not at all, 1 = fully
            armFollowSupport: same for the left hand while firing and cycling (the gun turns inside the hand)
            armSlide: in animations the hands slide along the gun instead of the arms stretching
            armSlideTo: how far toward the stock a hand may slide, 0 = stock end, 1 = muzzle
            armInspectDrop: in inspect animations, how far the left hand drops on screen when the gun lies on its side, arm pixels
            armStretch: how much an arm may stretch in animations before the hand starts sliding, 0.1 = 10%
            armPartRight, armPartLeft: model part the hand moves with (a pump: SPAS-12 PumpGrip), empty = the gun's body
            armReleaseLeft: NTM animation bus (a turn angle) during which the left hand lets go (sawn-off Maresleg: FLIP), empty = never
            armReleaseMove: where the released left hand moves and back, arm pixels: x (+ left), y (+ up), z (+ forward)
            armReleaseRight, armReleaseMoveRight: the same for the right hand (default move 0,0,0 = it stays where it was)
            armLeftKeys: the left hand goes around the part it holds during NTM animations, per animation:
              "RELOAD 0:-90 240:90 1250:90 1500:-90; INSPECT ..." = milliseconds:angle, angle around the part
              (-90 under, 0 the gun's left side, 90 on top, 180 right side); empty = the hand stays put
            armRightCarryReload, armLeftCarryReload: used instead of armRightCarry / armLeftCarry during reloads, empty = the same
            armRightCarry, armLeftCarry: the hand carries something an NTM animation bus moves, "<part> <bus> <grab ms> x,y,z [dx,dy,dz]":
              the bus moves it within that part, the hand holds point x,y,z from side dx,dy,dz (default 0,0,-1 = behind;
              the side's length is the distance in half arm widths, 1 = the point on the hand's surface),
              and before the grab time it reaches for where the thing will be then (Old Classic: "BarrelShort SHELLS 900 0,0,-1.75")
              several buses and points split by | ("Barrel SHELL1|SHELL2 0 x,y,z|x,y,z"): the one whose bus moves now (Liberator)
            armRightCarryKeys, armLeftCarryKeys: how much the hand is on the carried thing, per animation:
              "RELOAD 650:0 900:1 1300:1 1500:0" = ms:weight; ms:weight/b takes the thing where the bus has it at b ms
              (walking b back retraces its path); ms:weight@x,y,z = a fixed spot instead; RELOAD/<bus> = only when that bus plays
            armLeftPath, armRightPath: the hand goes from part to part during an NTM animation, per animation:
              "RELOAD 0:grip 60:Lever@0.5,1,-7 200:Lever@0.5,1,-7 260:Hood@0,1,-5.3/0,1,0 ...; INSPECT ..." = ms:target,
              target = grip (its place on the gun) or <part>@x,y,z[/dx,dy,dz]: point x,y,z of that part as drawn now
              (moved by the animation), held from side dx,dy,dz (default 0,0,-1, length as in armLeftCarry);
              <part>#last / <part>#n = the last / n-th (from 0) time that part is drawn this frame (a belt drawn link by link).
              Between two keys the hand moves smoothly from one target to the other; used instead of armLeftCarry.
              Part!@x,y,z anchors a fixed inner hand-end corner to the point instead of the hand centre.
              >~sx,sy,sz keeps the shoulder at that camera-space offset from the moving target (whole-arm travel).
              Append ^degrees to a target to key the wrist roll relative to its normal hold.
              A part may be of a second model the gun is drawn with (the Stinger's Rocket): its x,y,z are then in that model's own axes.
              The part Rest is the gun where it would be with no animation: a hand that lets go of a gun thrown up waits there.
              Append * to a target (last) to pass through it without stopping, on a smooth curve; else the hand stops at each key.
              ...[/dx,dy,dz]>sx,sy,sz moves the shoulder end of the arm by sx,sy,sz in view space (y up, z back; x on the left arm: + = left):
              turns the arm (Sexy's box: the shoulder end to the left, ">0.65,0,0", so the arm misses the gun)
            armPathMinLength: an arm on its path (armLeftPath) shows at least this many arm pixels (0 = cut wherever
              the reach plane cuts it; a hand right in front of the eye then shows only a pixel or two)
            armRightPathAimed, armLeftPathAimed: false = in a shot, also a dry one, the hand follows its path from the hip only and stays at its grip while the gun is aimed (a bolt by the eye: the hand on it covers the sights)
            armPathTimes: named times for armLeftPath / armRightPath, "release=2350,grab=1400": a key's ms may then be
              a name or name+ms / name-ms ("release:Magazine@... release+300:Gun@..."), so a moment is set in one place
            instantSwitch: switching to or from an NTM gun shows the new slot at once: the old gun is not drawn up
              until the next tick, and the new gun starts its draw animation without waiting for the server
            aimOnRightButton: a gun that aims (NTM: on the middle mouse button) aims with the right button, and its second
              action moves to the middle button; a gun that does not aim (SPAS-12, akimbo pairs) keeps it on the right
            clickAim: a bullet flies where the player looked in the frame of the click, and a burst follows the camera
              frame by frame (false = as in NTM: along the turn the server heard with the last tick's move packet)
            bulletFx: particles and sounds of bullets (block hits, a bullet whizzing past, the in-flight sound) by the
              rules in config/ntmarms-bullets.txt
            hitVolume: loudness of bullet hit sounds, times each hit rule's volume (1 = as the rules say, 0 = silent, up to 4;
              above 1 the same sound is played several times at once, Minecraft goes no louder than 1; explosive rounds
              no louder than 1, their blast is loud enough). /ntmarms hitvolume
            aiVoice: AI mobs' call-outs heard (contact, a grenade, a reload, falling back...; the server may turn them
              off, aiVoices)
            aiVoiceVolume: how loud they are, 0 to 1, times the game's Voice/Speech slider
            botRunGait: AI mobs' legs when they run (a march, a storm): vanilla (the steps as fast as vanilla's walk goes
              at most), tempo (fewer steps, nearer the run's own pace; the feet slide more), stride (longer steps at the
              same pace; the feet slide less); the mod's own legs only (going ahead, the runs recorded from people go
              at their own pace, their feet standing). /ntmarms botrungait
            botStrafe: AI mobs' legs when they go aside and back faster than a slow walk, and crouched any way: old (as
              before), turned (the legs run the way they go, the trunk turned half to it, the gun on the target; back,
              they run backwards), aside (the legs step aside and back under a trunk facing the target); the last two
              from recordings of people. The looks only: where they aim and hit is the same. /ntmarms botstrafe
            suppressionDarken: how much the screen darkens under fire (bullets past and hitting near, blasts near), 0 to 1,
              times the server's (at most 40 % darker at the edges, 22 % in the middle)
            suppressionMuffle: how much the other sounds go down under fire, 0 to 1, times the server's (the world's down to
              40 %, shots, blasts and bullets down to 79 % at most)
            casingMax: how many of NTM's spent casings are drawn at most, the nearest on screen (-1 = no limit, 0 = none);
              casings off screen or over 48 blocks away are never drawn. They lie and smoke as before
            shockGlitch: how much the HUD glitches and shakes when a shock shell hits you, 0 to 1, times the server's
              (the server may not let it go under its shockGlitchMin)
            holeCache: bullet holes kept on the graphics card in batches, rebuilt only when a hole comes or goes, not
              every frame (false = the old way, every hole sent again each frame)
            casingInstances: NTM's spent casings drawn by the graphics card, all of a kind in one draw (false = NTM's
              way, each casing sent again each frame); off by itself under an Iris shader pack
            armorInstances: NTM's suits (T-51, HEV and the rest), on 1.21.1 the guns in others' hands too, drawn by the
              graphics card, each piece's mesh kept there and only its place sent each frame (false = NTM's way, every vertex turned on the CPU each frame);
              off by itself under an Iris shader pack
            soundNoWait: a new sound no longer makes the frame wait while the sound thread is busy (many shots, Sound
              Physics); it starts in the sound thread's turn as before (false = the game's way)
            ntmRenderFixes: NTM blocks drawn as their textures are (NTM Decentralized Edition: the reinforced laminate
              and its pane, block and item, see-through as the glass they are, and see-through glass no longer hidden
              behind NTM's explosion smoke; off = as NTM draws them). The laminate takes effect when the resources are
              loaded again (F3+T), the smoke at once
            voxelFire: NTM's fire drawn as glowing cubes (false = NTM's own flames)
            Every value except enabled can be overridden per gun in config/ntmarms-guns.properties
            (hbm\\:gun_maresleg.armRollLeft = -55).
            Hand positions per gun: <gun>.right / <gun>.left there""";

    // quality presets: keys -> value; high is the built-in defaults
    static final java.util.Map<String, java.util.Map<String, String>> PRESETS = QualityTable.presets();

    private static final Properties GLOBAL = new Properties();
    // with the new settings: what the older file has (a developer's), and what a command set till the game ends
    private static final Properties OLDER = new Properties();
    private static final java.util.Map<String, String> SESSION = new java.util.concurrent.ConcurrentHashMap<>();
    private static int settingsRead = -1;
    private static final Properties BUILTIN = snapshot();
    private static String selected;

    // the gun whose values are in effect (null = none)
    public static String selectedGun() {
        return selected;
    }
    private static int selectedVersion = -1;
    private static Path file;
    private static long stamp = Long.MIN_VALUE;
    private static long nextCheck;

    private Config() {
    }

    /**
     * What the version does when the settings file has been changed and is read again, before its values are: on
     * 26.2 the pistol's hip defaults measured against the old values are dropped (PistolHold). Found through the
     * version's root (CoreServices); without a version nothing.
     */
    public interface Reread {
        void reread();
    }

    private static final class Found {
        static final Reread REREAD = CoreServices.load(Reread.class, () -> {});
    }

    public static void poll() {
        long now = System.currentTimeMillis();
        if (now < nextCheck) return;
        nextCheck = now + 1000;
        Grips.poll();
        if (GameSettings.on()) {
            pollSettings();
            return;
        }
        try {
            if (file == null) file = GameSettings.config().resolve(FILE);
            if (!Files.exists(file)) {
                save();
            }
            long modified = Files.getLastModifiedTime(file).toMillis();
            if (modified == stamp) return;
            stamp = modified;
            Found.REREAD.reread();
            Properties p = new Properties();
            try (Reader r = Files.newBufferedReader(file)) {
                p.load(r);
            }
            GLOBAL.clear();
            GLOBAL.putAll(p);
            selected = null;
            selectedVersion = -1; // with no gun in hand nothing else tells select that it is to apply them
            ModLog.LOGGER.info("Loaded {}", file);
        } catch (IOException | RuntimeException e) {
            ModLog.LOGGER.warn("Could not read {}", file, e);
        }
    }

    /** the files looked at again at the next frame, not up to a second later (the settings' screen changed one) */
    public static void soon() {
        nextCheck = 0;
    }

    // the settings' file, and in a developer's game the older one on top: a key there at the mod's own value (the file
    // was once written with every key) says nothing
    private static void pollSettings() {
        boolean older = GameSettings.oldFiles() && pollOlder();
        GameSettings.PLAYER.poll();
        int read = GameSettings.PLAYER.version();
        if (!older && read == settingsRead) return;
        settingsRead = read;
        Found.REREAD.reread();
        GLOBAL.clear();
        GLOBAL.putAll(GameSettings.PLAYER.keys());
        for (String k : OLDER.stringPropertyNames()) if (!same(OLDER.getProperty(k), BUILTIN.getProperty(k))) GLOBAL.setProperty(k, OLDER.getProperty(k));
        GLOBAL.putAll(SESSION);
        selected = null;
        selectedVersion = -1;
    }

    // the older file read again when it changed; true: it did
    private static boolean pollOlder() {
        try {
            Path f = GameSettings.config().resolve(FILE);
            long modified = Files.exists(f) ? Files.getLastModifiedTime(f).toMillis() : 0L;
            if (modified == stamp) return false;
            stamp = modified;
            OLDER.clear();
            if (modified != 0L) try (Reader r = Files.newBufferedReader(f)) {
                OLDER.load(r);
            }
            ModLog.LOGGER.info("Loaded {}", f);
            return true;
        } catch (IOException | RuntimeException e) {
            ModLog.LOGGER.warn("Could not read {}", FILE, e);
            return false;
        }
    }

    // Values in effect for one gun: built-in defaults, then the global file, then the gun's overrides.
    // Called every frame with the held gun; re-applies only when something changed.
    public static void select(String gun) {
        int v = Grips.version();
        if (java.util.Objects.equals(gun, selected) && v == selectedVersion) return;
        selected = gun;
        selectedVersion = v;
        Properties p = layered(BUILTIN, GLOBAL);
        boolean on = bool(p, "enabled", true);
        if (gun != null) p.putAll(Grips.overrides(gun));
        apply(p);
        enabled = on;
        if (TestLog.client) {
            String q = quality + " " + holeMax + " " + holeMaxMachines + " " + holeLife + " " + particleScale;
            if (!q.equals(loggedQuality)) {
                loggedQuality = q;
                logQuality();
            }
        }
    }

    private static String loggedQuality;

    // the test log: the preset and what it set, and the preset keys the global file holds changed by hand
    static void logQuality() {
        java.util.Map<String, String> preset = PRESETS.get(quality);
        java.util.List<String> byHand = new java.util.ArrayList<>();
        if (preset != null) for (String k : preset.keySet()) {
            String mine = GLOBAL.getProperty(k);
            if (mine != null && !same(mine, BUILTIN.getProperty(k))) byHand.add(k);
        }
        TestLog.c(-1, "quality", "preset", quality, "holeMax", holeMax, "holeMaxMachines", holeMaxMachines, "holeLife", holeLife,
                "particleScale", particleScale, "byHand", String.join(",", byHand));
    }

    // built-in defaults, the quality preset, then the global file; a preset key the file holds at its built-in value
    // (the file is written with every key) takes the preset's value, one changed by hand keeps it
    static Properties layered(Properties builtin, Properties global) {
        // forEach, not putAll: putAll walks entrySet, which snapshot()'s properties sort on every call; the same map in the
        // end. Not sized up front: Properties(int) is Java 10's, and 1.12.2 runs core on Java 8 (OldJavaCallsTest)
        Properties p = new Properties();
        builtin.forEach(p::put);
        global.forEach(p::put);
        java.util.Map<String, String> preset = PRESETS.get(p.getProperty("quality", "high").trim().toLowerCase(java.util.Locale.ROOT));
        if (preset != null) {
            preset.forEach((k, v) -> {
                String mine = global.getProperty(k);
                if (mine == null || same(mine, builtin.getProperty(k))) p.setProperty(k, v);
            });
        }
        return p;
    }

    private static boolean same(String a, String b) {
        if (b == null) return false;
        try {
            return Float.parseFloat(a.trim()) == Float.parseFloat(b.trim());
        } catch (NumberFormatException e) {
            return a.trim().equals(b.trim());
        }
    }

    // count particles at share `scale`, rounded up or down at random so the average stays count * scale
    public static int scaledCount(int count, float scale, double roll) {
        return (int) Math.floor(count * Math.max(0F, scale) + roll);
    }

    public static boolean isKey(String key) {
        return BUILTIN.containsKey(key);
    }

    public static java.util.Set<String> keys() {
        return new java.util.TreeSet<>(BUILTIN.stringPropertyNames());
    }

    // the mod's own default, before the player's global file
    public static String codeValue(String key) {
        return BUILTIN.getProperty(key);
    }

    public static String globalValue(String key) {
        return GLOBAL.getProperty(key, BUILTIN.getProperty(key));
    }

    private static void apply(Properties p) {
        enabled = bool(p, "enabled", enabled);
        hipX = num(p, "hipX", hipX);
        tracers = bool(p, "tracers", tracers);
        bulletHoles = bool(p, "bulletHoles", bulletHoles);
        tracerLength = num(p, "tracerLength", tracerLength);
        tracerWidth = num(p, "tracerWidth", tracerWidth);
        holeLife = num(p, "holeLife", holeLife);
        holeSize = num(p, "holeSize", holeSize);
        scorchSize = num(p, "scorchSize", scorchSize);
        holeMax = Math.round(num(p, "holeMax", holeMax));
        holeMaxMachines = Math.round(num(p, "holeMaxMachines", holeMaxMachines));
        quality = Quality.read(p.getProperty("quality", quality));
        particleScale = num(p, "particleScale", particleScale);
        modelTilt = p.getProperty("modelTilt", modelTilt).trim();
        hipY = num(p, "hipY", hipY);
        hipZ = num(p, "hipZ", hipZ);
        hipAnim = p.getProperty("hipAnim", hipAnim).trim();
        cameraScale = num(p, "cameraScale", cameraScale);
        cameraTime = Math.max(0.05F, num(p, "cameraTime", cameraTime));
        cameraShake = num(p, "cameraShake", cameraShake);
        cameraClimb = Math.clamp(num(p, "cameraClimb", cameraClimb), 0F, 1F);
        cameraClimbDeg = Math.clamp(num(p, "cameraClimbDeg", cameraClimbDeg), 0F, 10F);
        cameraDriftDeg = Math.clamp(num(p, "cameraDriftDeg", cameraDriftDeg), 0F, 10F);
        cameraClimbRamp = Math.clamp(num(p, "cameraClimbRamp", cameraClimbRamp), 0F, 100F);
        kickPreset = p.getProperty("kickPreset", kickPreset).trim();
        cameraPreset = p.getProperty("cameraPreset", cameraPreset).trim();
        cameraPitch = p.getProperty("cameraPitch", cameraPitch).trim();
        cameraYaw = p.getProperty("cameraYaw", cameraYaw).trim();
        cameraRoll = p.getProperty("cameraRoll", cameraRoll).trim();
        kickPitch = p.getProperty("kickPitch", kickPitch).trim();
        kickYaw = p.getProperty("kickYaw", kickYaw).trim();
        kickRoll = p.getProperty("kickRoll", kickRoll).trim();
        kickPosY = p.getProperty("kickPosY", kickPosY).trim();
        kickPosZ = p.getProperty("kickPosZ", kickPosZ).trim();
        modelKick = num(p, "modelKick", modelKick);
        adsRecoil = Math.clamp(num(p, "adsRecoil", adsRecoil), 0F, 1F);
        modelRotate = num(p, "modelRotate", modelRotate);
        modelSpeed = Math.max(0.05F, num(p, "modelSpeed", modelSpeed));
        ntmRecoilAnim = num(p, "ntmRecoilAnim", ntmRecoilAnim);
        float proneKick = num(p, "proneRecoil", proneRecoil);
        proneRecoil = Float.isNaN(proneKick) ? 0.5F : Math.clamp(proneKick, 0F, 1F);
        proneHold = bool(p, "proneHold", proneHold);
        hideOffhand = bool(p, "hideOffhand", hideOffhand);
        waterSplash = bool(p, "waterSplash", waterSplash);
        gunWeightTooltip = bool(p, "gunWeightTooltip", gunWeightTooltip);
        waterBodyMax = Math.clamp(Math.round(num(p, "waterBodyMax", waterBodyMax)), 0, 2000);
        float life = num(p, "waterBodyLife", waterBodyLife);
        if (Float.isFinite(life)) waterBodyLife = Math.clamp(life, 1F, 600F);
        float bodyScale = num(p, "waterBodyScale", waterBodyScale);
        if (Float.isFinite(bodyScale)) waterBodyScale = Math.clamp(bodyScale, 0.25F, 4F);
        cornerHud = bool(p, "cornerHud", cornerHud);
        hitMarker = bool(p, "hitMarker", hitMarker);
        damageIndicator = bool(p, "damageIndicator", damageIndicator);
        ammoMenu = p.getProperty("ammoMenu", ammoMenu).trim().toLowerCase(java.util.Locale.ROOT);
        try {
            ammoMenuColor = Integer.parseInt(p.getProperty("ammoMenuColor", String.format("%06x", ammoMenuColor)).trim().replace("#", ""), 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            ammoMenuColor = 0xFF8C1A;
        }
        arms = bool(p, "arms", arms);
        armArmor = bool(p, "armArmor", armArmor);
        armScale = num(p, "armScale", armScale);
        armRollRight = num(p, "armRollRight", armRollRight);
        armRollLeft = num(p, "armRollLeft", armRollLeft);
        armMaxScale = num(p, "armMaxScale", armMaxScale);
        armDirRight = vec(p, "armDirRight", armDirRight);
        armDirLeft = vec(p, "armDirLeft", armDirLeft);
        armReachRight = num(p, "armReachRight", armReachRight);
        armReachLeft = num(p, "armReachLeft", armReachLeft);
        armFollow = num(p, "armFollow", armFollow);
        armFollowSupport = num(p, "armFollowSupport", armFollowSupport);
        armSlide = bool(p, "armSlide", armSlide);
        armPistolScale = bool(p, "armPistolScale", armPistolScale);
        armSlideTo = num(p, "armSlideTo", armSlideTo);
        armStretch = num(p, "armStretch", armStretch);
        armInspectDrop = num(p, "armInspectDrop", armInspectDrop);
        armPartRight = p.getProperty("armPartRight", armPartRight).trim();
        armPartLeft = p.getProperty("armPartLeft", armPartLeft).trim();
        armReleaseLeft = p.getProperty("armReleaseLeft", armReleaseLeft).trim();
        armReleaseMove = vec(p, "armReleaseMove", armReleaseMove);
        armReleaseRight = p.getProperty("armReleaseRight", armReleaseRight).trim();
        armReleaseMoveRight = vec(p, "armReleaseMoveRight", armReleaseMoveRight);
        armLeftKeys = p.getProperty("armLeftKeys", armLeftKeys).trim();
        armRightCarry = p.getProperty("armRightCarry", armRightCarry).trim();
        armRightCarryKeys = p.getProperty("armRightCarryKeys", armRightCarryKeys).trim();
        armLeftCarry = p.getProperty("armLeftCarry", armLeftCarry).trim();
        armLeftCarryReload = p.getProperty("armLeftCarryReload", armLeftCarryReload).trim();
        armRightCarryReload = p.getProperty("armRightCarryReload", armRightCarryReload).trim();
        armLeftCarryKeys = p.getProperty("armLeftCarryKeys", armLeftCarryKeys).trim();
        armLeftPath = p.getProperty("armLeftPath", armLeftPath).trim();
        armRightPath = p.getProperty("armRightPath", armRightPath).trim();
        armRightPathAimed = bool(p, "armRightPathAimed", armRightPathAimed);
        armLeftPathAimed = bool(p, "armLeftPathAimed", armLeftPathAimed);
        armLeftAdjustments = p.getProperty("armLeftAdjustments", armLeftAdjustments).trim();
        armRightAdjustments = p.getProperty("armRightAdjustments", armRightAdjustments).trim();
        armPathMinLength = num(p, "armPathMinLength", armPathMinLength);
        armPathTimes = p.getProperty("armPathTimes", armPathTimes).trim();
        armInspectReleaseMs = num(p, "armInspectReleaseMs", -1F);
        instantSwitch = bool(p, "instantSwitch", instantSwitch);
        aimOnRightButton = bool(p, "aimOnRightButton", aimOnRightButton);
        clickAim = bool(p, "clickAim", clickAim);
        bulletFx = bool(p, "bulletFx", bulletFx);
        hitVolume = Math.max(0F, Math.min(4F, num(p, "hitVolume", hitVolume)));
        aiVoice = bool(p, "aiVoice", aiVoice);
        aiVoiceVolume = Math.max(0F, Math.min(1F, num(p, "aiVoiceVolume", aiVoiceVolume)));
        botRunGait = p.getProperty("botRunGait", botRunGait).trim().toLowerCase(java.util.Locale.ROOT);
        botStrafe = p.getProperty("botStrafe", botStrafe).trim().toLowerCase(java.util.Locale.ROOT);
        suppressionDarken = Math.max(0F, Math.min(1F, num(p, "suppressionDarken", suppressionDarken)));
        suppressionMuffle = Math.max(0F, Math.min(1F, num(p, "suppressionMuffle", suppressionMuffle)));
        casingMax = Math.max(-1, Math.min(16384, Math.round(num(p, "casingMax", casingMax))));
        shockGlitch = Math.max(0F, Math.min(1F, num(p, "shockGlitch", shockGlitch)));
        holeCache = bool(p, "holeCache", holeCache);
        casingInstances = bool(p, "casingInstances", casingInstances);
        armorInstances = bool(p, "armorInstances", armorInstances);
        soundNoWait = bool(p, "soundNoWait", soundNoWait);
        ntmRenderFixes = bool(p, "ntmRenderFixes", ntmRenderFixes);
        armBaseRight = num(p, "armBaseRight", armBaseRight);
        armBaseLeft = num(p, "armBaseLeft", armBaseLeft);
        armLoadScaleRight = num(p, "armLoadScaleRight", armLoadScaleRight);
        armLoadScaleLeft = num(p, "armLoadScaleLeft", armLoadScaleLeft);
        armInspectScale = num(p, "armInspectScale", armInspectScale);
        armLength = num(p, "armLength", armLength);
        armLoadRollRight = num(p, "armLoadRollRight", armLoadRollRight);
        armLoadRollLeft = num(p, "armLoadRollLeft", armLoadRollLeft);
        armCarryKeepAngle = bool(p, "armCarryKeepAngle", armCarryKeepAngle);
        armPathBlend = bool(p, "armPathBlend", armPathBlend);
        armPathOwnSize = bool(p, "armPathOwnSize", armPathOwnSize);
        armSwitchMs = num(p, "armSwitchMs", armSwitchMs);
        armSlideNearest = bool(p, "armSlideNearest", armSlideNearest);
        armLeftHide = p.getProperty("armLeftHide", armLeftHide).trim();
        armRightHide = p.getProperty("armRightHide", armRightHide).trim();
        armAroundTopDrop = num(p, "armAroundTopDrop", armAroundTopDrop);
        armAroundShift = num(p, "armAroundShift", armAroundShift);
        armCarryTurnRight = num(p, "armCarryTurnRight", armCarryTurnRight);
        armCarryTurnLeft = num(p, "armCarryTurnLeft", armCarryTurnLeft);
        armAroundShiftReload = num(p, "armAroundShiftReload", armAroundShiftReload);
        armAroundTopDropReload = num(p, "armAroundTopDropReload", armAroundTopDropReload);
        smokeWidth = num(p, "smokeWidth", smokeWidth);
        walkSway = num(p, "walkSway", walkSway);
        sprintPose = num(p, "sprintPose", sprintPose);
        pistolHold = num(p, "pistolHold", pistolHold);
        aimHold = num(p, "aimHold", aimHold);
        armScaleRight = num(p, "armScaleRight", armScaleRight);
        armScaleLeft = num(p, "armScaleLeft", armScaleLeft);
        armAimScaleRight = num(p, "armAimScaleRight", armAimScaleRight);
        armAimScaleLeft = num(p, "armAimScaleLeft", armAimScaleLeft);
        smokeQuality = Quality.readSmoke(p.getProperty("smokeQuality", smokeQuality));
        smokeMaxClouds = Math.clamp(Math.round(num(p, "smokeMaxClouds", smokeMaxClouds)), 1, 16);
        smokeDistance = Math.clamp(num(p, "smokeDistance", smokeDistance), 8F, 512F);
        voxelFire = bool(p, "voxelFire", voxelFire);
    }

    private static Properties snapshot() {
        Properties p = new Properties() {
            // keep a stable, readable order
            @Override
            public synchronized java.util.Set<java.util.Map.Entry<Object, Object>> entrySet() {
                java.util.Set<java.util.Map.Entry<Object, Object>> s = new java.util.LinkedHashSet<>();
                super.entrySet().stream().sorted(java.util.Comparator.comparing(e -> e.getKey().toString())).forEach(s::add);
                return s;
            }
        };
        p.setProperty("enabled", Boolean.toString(enabled));
        p.setProperty("hipX", Float.toString(hipX));
        p.setProperty("tracers", Boolean.toString(tracers));
        p.setProperty("bulletHoles", Boolean.toString(bulletHoles));
        p.setProperty("tracerLength", Float.toString(tracerLength));
        p.setProperty("tracerWidth", Float.toString(tracerWidth));
        p.setProperty("holeLife", Float.toString(holeLife));
        p.setProperty("holeSize", Float.toString(holeSize));
        p.setProperty("scorchSize", Float.toString(scorchSize));
        p.setProperty("holeMax", Integer.toString(holeMax));
        p.setProperty("holeMaxMachines", Integer.toString(holeMaxMachines));
        p.setProperty("quality", quality);
        p.setProperty("particleScale", Float.toString(particleScale));
        p.setProperty("modelTilt", modelTilt);
        p.setProperty("hipY", Float.toString(hipY));
        p.setProperty("hipZ", Float.toString(hipZ));
        p.setProperty("hipAnim", hipAnim);
        p.setProperty("cameraScale", Float.toString(cameraScale));
        p.setProperty("cameraTime", Float.toString(cameraTime));
        p.setProperty("cameraShake", Float.toString(cameraShake));
        p.setProperty("cameraClimb", Float.toString(cameraClimb));
        p.setProperty("cameraClimbDeg", Float.toString(cameraClimbDeg));
        p.setProperty("cameraDriftDeg", Float.toString(cameraDriftDeg));
        p.setProperty("cameraClimbRamp", Float.toString(cameraClimbRamp));
        p.setProperty("kickPreset", kickPreset);
        p.setProperty("cameraPreset", cameraPreset);
        p.setProperty("cameraPitch", cameraPitch);
        p.setProperty("cameraYaw", cameraYaw);
        p.setProperty("cameraRoll", cameraRoll);
        p.setProperty("kickPitch", kickPitch);
        p.setProperty("kickYaw", kickYaw);
        p.setProperty("kickRoll", kickRoll);
        p.setProperty("kickPosY", kickPosY);
        p.setProperty("kickPosZ", kickPosZ);
        p.setProperty("modelKick", Float.toString(modelKick));
        p.setProperty("adsRecoil", Float.toString(adsRecoil));
        p.setProperty("modelRotate", Float.toString(modelRotate));
        p.setProperty("modelSpeed", Float.toString(modelSpeed));
        p.setProperty("ntmRecoilAnim", Float.toString(ntmRecoilAnim));
        p.setProperty("proneRecoil", Float.toString(proneRecoil));
        p.setProperty("proneHold", Boolean.toString(proneHold));
        p.setProperty("hideOffhand", Boolean.toString(hideOffhand));
        p.setProperty("waterSplash", Boolean.toString(waterSplash));
        p.setProperty("gunWeightTooltip", Boolean.toString(gunWeightTooltip));
        p.setProperty("waterBodyMax", Integer.toString(waterBodyMax));
        p.setProperty("waterBodyLife", Float.toString(waterBodyLife));
        p.setProperty("waterBodyScale", Float.toString(waterBodyScale));
        p.setProperty("cornerHud", Boolean.toString(cornerHud));
        p.setProperty("hitMarker", Boolean.toString(hitMarker));
        p.setProperty("damageIndicator", Boolean.toString(damageIndicator));
        p.setProperty("ammoMenu", ammoMenu);
        p.setProperty("ammoMenuColor", String.format("%06x", ammoMenuColor));
        p.setProperty("arms", Boolean.toString(arms));
        p.setProperty("armArmor", Boolean.toString(armArmor));
        p.setProperty("armScale", Float.toString(armScale));
        p.setProperty("armRollRight", Float.toString(armRollRight));
        p.setProperty("armRollLeft", Float.toString(armRollLeft));
        p.setProperty("armMaxScale", Float.toString(armMaxScale));
        p.setProperty("armDirRight", armDirRight[0] + "," + armDirRight[1] + "," + armDirRight[2]);
        p.setProperty("armDirLeft", armDirLeft[0] + "," + armDirLeft[1] + "," + armDirLeft[2]);
        p.setProperty("armReachRight", Float.toString(armReachRight));
        p.setProperty("armReachLeft", Float.toString(armReachLeft));
        p.setProperty("armFollow", Float.toString(armFollow));
        p.setProperty("armFollowSupport", Float.toString(armFollowSupport));
        p.setProperty("armSlide", Boolean.toString(armSlide));
        p.setProperty("armPistolScale", Boolean.toString(armPistolScale));
        p.setProperty("armSlideTo", Float.toString(armSlideTo));
        p.setProperty("armStretch", Float.toString(armStretch));
        p.setProperty("armInspectDrop", Float.toString(armInspectDrop));
        p.setProperty("armPartRight", armPartRight);
        p.setProperty("armPartLeft", armPartLeft);
        p.setProperty("armReleaseLeft", armReleaseLeft);
        p.setProperty("armReleaseMove", armReleaseMove[0] + "," + armReleaseMove[1] + "," + armReleaseMove[2]);
        p.setProperty("armReleaseRight", armReleaseRight);
        p.setProperty("armReleaseMoveRight", armReleaseMoveRight[0] + "," + armReleaseMoveRight[1] + "," + armReleaseMoveRight[2]);
        p.setProperty("armLeftKeys", armLeftKeys);
        p.setProperty("armRightCarry", armRightCarry);
        p.setProperty("armRightCarryKeys", armRightCarryKeys);
        p.setProperty("armLeftCarry", armLeftCarry);
        p.setProperty("armLeftCarryReload", armLeftCarryReload);
        p.setProperty("armRightCarryReload", armRightCarryReload);
        p.setProperty("armLeftCarryKeys", armLeftCarryKeys);
        p.setProperty("armLeftPath", armLeftPath);
        p.setProperty("armRightPath", armRightPath);
        p.setProperty("armRightPathAimed", Boolean.toString(armRightPathAimed));
        p.setProperty("armLeftPathAimed", Boolean.toString(armLeftPathAimed));
        p.setProperty("armLeftAdjustments", armLeftAdjustments);
        p.setProperty("armRightAdjustments", armRightAdjustments);
        p.setProperty("armPathMinLength", Float.toString(armPathMinLength));
        p.setProperty("armPathTimes", armPathTimes);
        p.setProperty("armInspectReleaseMs", Float.toString(armInspectReleaseMs));
        p.setProperty("instantSwitch", Boolean.toString(instantSwitch));
        p.setProperty("aimOnRightButton", Boolean.toString(aimOnRightButton));
        p.setProperty("clickAim", Boolean.toString(clickAim));
        p.setProperty("bulletFx", Boolean.toString(bulletFx));
        p.setProperty("hitVolume", Float.toString(hitVolume));
        p.setProperty("aiVoice", Boolean.toString(aiVoice));
        p.setProperty("aiVoiceVolume", Float.toString(aiVoiceVolume));
        p.setProperty("botRunGait", botRunGait);
        p.setProperty("botStrafe", botStrafe);
        p.setProperty("suppressionDarken", Float.toString(suppressionDarken));
        p.setProperty("suppressionMuffle", Float.toString(suppressionMuffle));
        p.setProperty("casingMax", Integer.toString(casingMax));
        p.setProperty("shockGlitch", Float.toString(shockGlitch));
        p.setProperty("holeCache", Boolean.toString(holeCache));
        p.setProperty("casingInstances", Boolean.toString(casingInstances));
        p.setProperty("armorInstances", Boolean.toString(armorInstances));
        p.setProperty("soundNoWait", Boolean.toString(soundNoWait));
        p.setProperty("ntmRenderFixes", Boolean.toString(ntmRenderFixes));
        p.setProperty("armBaseRight", Float.toString(armBaseRight));
        p.setProperty("armBaseLeft", Float.toString(armBaseLeft));
        p.setProperty("armLoadScaleRight", Float.toString(armLoadScaleRight));
        p.setProperty("armLoadScaleLeft", Float.toString(armLoadScaleLeft));
        p.setProperty("armInspectScale", Float.toString(armInspectScale));
        p.setProperty("armLength", Float.toString(armLength));
        p.setProperty("armLoadRollRight", Float.toString(armLoadRollRight));
        p.setProperty("armLoadRollLeft", Float.toString(armLoadRollLeft));
        p.setProperty("armCarryKeepAngle", Boolean.toString(armCarryKeepAngle));
        p.setProperty("armPathBlend", Boolean.toString(armPathBlend));
        p.setProperty("armPathOwnSize", Boolean.toString(armPathOwnSize));
        p.setProperty("armSwitchMs", Float.toString(armSwitchMs));
        p.setProperty("armSlideNearest", Boolean.toString(armSlideNearest));
        p.setProperty("armLeftHide", armLeftHide);
        p.setProperty("armRightHide", armRightHide);
        p.setProperty("armAroundTopDrop", Float.toString(armAroundTopDrop));
        p.setProperty("armAroundShift", Float.toString(armAroundShift));
        p.setProperty("armCarryTurnRight", Float.toString(armCarryTurnRight));
        p.setProperty("armCarryTurnLeft", Float.toString(armCarryTurnLeft));
        p.setProperty("armAroundShiftReload", Float.toString(armAroundShiftReload));
        p.setProperty("armAroundTopDropReload", Float.toString(armAroundTopDropReload));
        p.setProperty("smokeWidth", Float.toString(smokeWidth));
        p.setProperty("walkSway", Float.toString(walkSway));
        p.setProperty("sprintPose", Float.toString(sprintPose));
        p.setProperty("pistolHold", Float.toString(pistolHold));
        p.setProperty("aimHold", Float.toString(aimHold));
        p.setProperty("armScaleRight", Float.toString(armScaleRight));
        p.setProperty("armScaleLeft", Float.toString(armScaleLeft));
        p.setProperty("armAimScaleRight", Float.toString(armAimScaleRight));
        p.setProperty("armAimScaleLeft", Float.toString(armAimScaleLeft));
        p.setProperty("smokeQuality", smokeQuality);
        p.setProperty("smokeMaxClouds", Integer.toString(smokeMaxClouds));
        p.setProperty("smokeDistance", Float.toString(smokeDistance));
        p.setProperty("voxelFire", Boolean.toString(voxelFire));
        return p;
    }

    // one key changed (for commands), read back on the next poll: the setting it is of; one that is no setting of the
    // player's any more counts till the game ends, in a developer's game it goes into the older file
    private static void setSetting(String key, String value) throws IOException {
        nextCheck = 0;
        settingsRead = -1;
        Path older = GameSettings.config().resolve(FILE);
        if (!GameSettings.oldFiles() || !OLDER.containsKey(key)) {
            for (Setting s : GameSettings.PLAYER.table()) {
                if (!s.ready || !key.equals(s.key())) continue;
                String v = s.was(value);
                if (v == null && GameSettings.oldFiles()) break;
                if (v == null) throw new IOException(s.id + " = " + value + ": expected " + s.expected());
                GameSettings.PLAYER.set(s, v);
                return;
            }
            if (!GameSettings.oldFiles()) {
                SESSION.put(key, value);
                return;
            }
        }
        Properties p = new Properties();
        if (Files.exists(older)) try (Reader r = Files.newBufferedReader(older)) {
            p.load(r);
        }
        p.setProperty(key, value);
        SettingsFile.write(older, w -> p.store(w, null));
        stamp = Long.MIN_VALUE;
    }

    // one key of config/ntmarms.properties changed in the file (for commands); the file is read back on the next poll
    public static void setInFile(String key, String value) throws IOException {
        if (GameSettings.on()) {
            setSetting(key, value);
            return;
        }
        if (file == null) file = GameSettings.config().resolve(FILE);
        if (!Files.exists(file)) save();
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file)) {
            p.load(r);
        }
        p.setProperty(key, value);
        SettingsFile.write(file, w -> p.store(w, HEADER));
        // the next poll reads it: not one in a second, nor none (two writes may bear the same time)
        nextCheck = 0;
        stamp = Long.MIN_VALUE;
    }

    // a new file: the mod's own values. Not those in effect: they are the gun's in hand, and would become every gun's
    private static void save() throws IOException {
        SettingsFile.write(file, w -> BUILTIN.store(w, HEADER));
    }

    private static float num(Properties p, String key, float def) {
        String v = p.getProperty(key);
        if (v == null) return def;
        try {
            return Float.parseFloat(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static float[] vec(Properties p, String key, float[] def) {
        String v = p.getProperty(key);
        if (v == null) return def;
        String[] parts = v.split(",");
        if (parts.length != 3) return def;
        try {
            return new float[] {Float.parseFloat(parts[0].trim()), Float.parseFloat(parts[1].trim()), Float.parseFloat(parts[2].trim())};
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static boolean bool(Properties p, String key, boolean def) {
        String v = p.getProperty(key);
        return v == null ? def : Boolean.parseBoolean(v.trim());
    }
}
