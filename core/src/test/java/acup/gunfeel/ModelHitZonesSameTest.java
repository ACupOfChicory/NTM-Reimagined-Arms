package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

// H1: 26.2's ModelHits zones before (Old: word for word, but layered, which takes the game's Entity) against core's
// ModelHitZones (the same text, the points three doubles for the game's Vec3), on a Vec3 written as 26.2's is. Every
// part name the platforms give (layers' armour draws, NTM suits' groups, the bare model) and others, under the four
// settings of modelHitboxesSuits and modelHitboxesHelmet; what is worn against the boxes caught; points on, in and
// off boxes straight, turned, skewed and flat: the results bit for bit, what was thrown the same. 26.2's
// ModelHitZonesVec3Test takes the old points' code on the game's own Vec3.
@SuppressWarnings({"unused", "all"})
class ModelHitZonesSameTest {
    // the game's Vec3 as 26.2 has it (javap of minecraft_26.2_client.jar): plain fields, dot and cross in that order,
    // subtract as add of the negated, length the root of the sum of the squares
    static final class Vec3 {
        final double x, y, z;

        Vec3(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        double dot(Vec3 o) {
            return x * o.x + y * o.y + z * o.z;
        }

        Vec3 cross(Vec3 o) {
            return new Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x);
        }

        Vec3 subtract(double a, double b, double c) {
            return add(-a, -b, -c);
        }

        Vec3 add(double a, double b, double c) {
            return new Vec3(x + a, y + b, z + c);
        }

        double length() {
            return Math.sqrt(x * x + y * y + z * z);
        }
    }

    // ---- the server's settings, as a server's sent ones (ReaimTimes reads them)

    static void flags(boolean suits, boolean helmet) {
        Map<String, String> v = new TreeMap<>();
        v.put("modelHitboxesSuits", String.valueOf(suits));
        v.put("modelHitboxesHelmet", String.valueOf(helmet));
        ServerSettings.useRemote(new ServerSettings.Snapshot("", v, Map.of(), ""));
    }

    @AfterEach
    void plain() {
        ServerSettings.useRemote(null);
    }

    // ---- the old zones

    static final class Old {
    static WornGear.Worn drawn(WornGear.Worn worn,List<ModelBox> boxes) {
        if(!worn.any()) return worn;
        var head=worn.head();
        if(head==WornGear.Head.ARMOR || head!=WornGear.Head.NONE && boxes.stream().anyMatch(b->b.part().contains("/wornHead/draws/")))
            head=WornGear.Head.NONE;
        return head==WornGear.Head.NONE?WornGear.Worn.NOTHING:new WornGear.Worn(head,false,false,false);
    }

    /**
     * What is worn, less the pieces an NTM suit draws by its own model (its groups among the pose's boxes): those are
     * caught as they are drawn and a shot on them takes the part they cover (suitPiece), so they grow no zone. Grown,
     * the head's and the arms' zones took the bare body by the neck and the shoulders where a suit leaves it open
     * (Bismuth, Diesel: 5 % of the shots on the body as the head or a limb).
     */
    static WornGear.Worn unsuited(WornGear.Worn worn,boolean[] ntm,List<ModelBox> boxes) {
        if(ntm==NONE_WORN) return worn;
        boolean[] own=new boolean[4];boolean any=false;
        for(var b:boxes) {
            int s=suitSlot(b.part());
            // by the piece's own group (an extra, a jetpack or a lamp, may ride on armour drawn as a layer); the helmet
            // as the head only with modelHitboxesHelmet (helmet())
            if(s<0 || !ntm[s] || own[s] || !SUIT_MAIN.contains(b.part().substring(b.part().lastIndexOf('/')+1)) || s==0 && !helmetsOn()) continue;
            own[s]=true;any=true;
        }
        if(!any) return worn;
        return new WornGear.Worn(own[0] && worn.head()==WornGear.Head.ARMOR?WornGear.Head.NONE:worn.head(),
                worn.chest() && !own[1],worn.legs() && !own[2],worn.feet() && !own[3]);
    }
    enum Zone { HEAD, LIMB, BODY }

    // a piece of armour as a layer's draw: NtmMeshHits' "<part>/armor/draws/0", Flywheel's ".../armor/slots/<n>/draws/<n>/tree/<part>"
    static boolean armourPiece(String name) {
        return name.contains("/armor/") && name.contains("/draws/");
    }

    // the part under a piece of armour, by its last name
    static Zone armourPartZone(String piece) {
        int tree=piece.indexOf("/tree/");
        String part=tree>=0?piece.substring(tree+6):piece.substring(0,piece.indexOf("/armor/"));
        return switch(WornGear.name(part)) {
            case "head","hat" -> Zone.HEAD;
            case "right_arm","left_arm","right_leg","left_leg",WornGear.FOREARM,WornGear.SHIN -> Zone.LIMB;
            default -> Zone.BODY;
        };
    }

    /** how far a point lies off a box's surface, blocks: out of it, or in from its nearest face */
    static double surface(ModelBox b,Vec3 p) {
        Vec3 u=new Vec3(b.ux(),b.uy(),b.uz()),v=new Vec3(b.vx(),b.vy(),b.vz()),w=new Vec3(b.wx(),b.wy(),b.wz());
        double det=u.dot(v.cross(w));if(!Double.isFinite(det) || Math.abs(det)<1e-12) return Double.POSITIVE_INFINITY;
        var d=p.subtract(b.x(),b.y(),b.z());
        double[] f={d.dot(v.cross(w))/det,u.dot(d.cross(w))/det,u.dot(v.cross(d))/det},len={u.length(),v.length(),w.length()};
        double out=0,in=Double.POSITIVE_INFINITY;
        for(int i=0;i<3;i++) {
            double o=Math.max(0,Math.max(-f[i],f[i]-1))*len[i];out+=o*o;
            in=Math.min(in,Math.min(f[i],1-f[i])*len[i]);
        }
        return out>0?Math.sqrt(out):in;
    }

    /** a shot lies on the face of the box it hit: further off any face than this, it lies on none (blocks, 1/50 px) */
    static final double ON_FACE=1.0/16/50;

    /**
     * The bots: the part of the piece of armour a shot (in the model's frame) lies on, or null when the box whose face
     * it lies on is no armour (the bare model: its own zones) or it lies on none. The nearest face of all the boxes is
     * the one hit: a shot through a helmet's open face onto the head lies on the head's face, within the helmet.
     */
    static Zone armourZone(List<ModelBox> boxes,Vec3 local) {
        ModelBox best=null;double least=ON_FACE;
        for(var b:boxes) { double d=surface(b,local);if(d<least) { least=d;best=b; } }
        return best==null || !armourPiece(best.part())?null:armourPartZone(best.part());
    }

    /** how far off a part's drawn surface a shot may lie and still be on it, blocks (1/8 px) */
    static final double ON_PART=1.0/16/8;

    /**
     * The part whose drawn surface (a cube's faces, a mesh's triangles) a shot (in the model's frame) lies on, the
     * nearest within {@link #ON_PART}, or null. A short probe across the point along each axis, both ways: the part the
     * shot met crosses it about its middle (the face it went in by or the one it would leave by), a part the point is
     * merely inside of at its start. Parts further off the point than that are not probed.
     */
    static ModelBox partAt(List<ModelBox> boxes,Vec3 local) {
        ModelBox best=null;double least=ON_PART;
        for(var b:boxes) {
            if(!b.containsPoint(local.x,local.y,local.z) && surface(b,local)>ON_PART) continue;
            for(int axis=0;axis<3;axis++) for(int sign=-1;sign<=1;sign+=2) {
                double dx=axis==0?sign*ON_PART:0,dy=axis==1?sign*ON_PART:0,dz=axis==2?sign*ON_PART:0;
                double t=b.clip(local.x-dx,local.y-dy,local.z-dz,local.x+dx,local.y+dy,local.z+dz);
                if(t<0) continue;
                double d=Math.abs(t-.5)*2*ON_PART;
                if(d<least) { least=d;best=b; }
            }
        }
        return best;
    }

    /**
     * The groups of NTM's own suit models ("mesh/<group>"; T-51, HEV, AJR, NCR, BJ, FAU, Trenchmaster and the rest),
     * by the piece that draws them and the part of the body it covers, as NTM's ArmorWorldRenderer registers them: the
     * helmet, the chest, the arms, the legs, the boots, and the extras on the helmet (eyes, lamps, a light) or the chest
     * (a jetpack, a fan, a glow, a cassette)
     */
    static final java.util.Set<String> SUIT_HELMETS=java.util.Set.of("Helmet","Head","Eyes","Lamps","Light");
    /** the helmet's groups X953 knew (modelHitboxesSuits off keeps them alone) */
    private static final java.util.Set<String> SUIT_HELMETS_X953=java.util.Set.of("Helmet","Head","Eyes");
    static final java.util.Set<String> SUIT_CHEST=java.util.Set.of("Chest","Body","Jetpack","Fan","Glow","Cassette");
    static final java.util.Set<String> SUIT_ARMS=java.util.Set.of("LeftArm","RightArm");
    static final java.util.Set<String> SUIT_LEGS=java.util.Set.of("LeftLeg","RightLeg");
    static final java.util.Set<String> SUIT_BOOTS=java.util.Set.of("LeftBoot","RightBoot","LeftFoot","RightFoot");
    /** the groups that are the piece itself, not an extra on it */
    private static final java.util.Set<String> SUIT_MAIN=java.util.Set.of("Helmet","Head","Chest","Body","LeftArm","RightArm","LeftLeg","RightLeg",
            "LeftBoot","RightBoot","LeftFoot","RightFoot");

    /** the slot whose piece draws a suit's group (0 head, 1 chest, 2 legs, 3 feet), or -1 for no group of a suit */
    static int suitSlot(String part) {
        if(!part.startsWith("mesh/") || part.startsWith("mesh/root")) return -1;
        String g=part.substring(part.lastIndexOf('/')+1);
        return SUIT_HELMETS.contains(g)?0:SUIT_CHEST.contains(g) || SUIT_ARMS.contains(g)?1:SUIT_LEGS.contains(g)?2:SUIT_BOOTS.contains(g)?3:-1;
    }

    /** the part of the body under a suit's group: the head, a limb (arms, legs, boots) or the body; null for none */
    static Zone suitZone(String part) {
        int slot=suitSlot(part);
        if(slot<0) return null;
        String g=part.substring(part.lastIndexOf('/')+1);
        return slot==0?Zone.HEAD:SUIT_CHEST.contains(g)?Zone.BODY:Zone.LIMB;
    }


    private static final boolean[] NONE_WORN=new boolean[4];


    /** the part a worn suit's group covers, or null when the part is no group of a piece worn */
    static Zone suitPiece(boolean[] worn,String part) {
        int slot=suitSlot(part);
        return slot<0 || !worn[slot]?null:suitZone(part);
    }

    /**
     * modelHitboxesHelmet (true; false: X949): a shot on a helmet is a shot in the head, whatever the helmet: vanilla's
     * or NTM's layer armour caught as its draw over the head, an NTM suit's own helmet model (it stands further off the
     * head than vanilla's 1.5 pixels the head's zone grows by: its edge was the body)
     * by the part's name; {@code headWorn}: an NTM helmet is worn on the head (a lamp or a light of it: with
     * modelHitboxesSuits)
     */
    static boolean helmet(boolean headWorn,String part) {
        if(armourPiece(part)) return armourPartZone(part)==Zone.HEAD;
        if(!headWorn || suitSlot(part)!=0) return false;
        return SUIT_HELMETS_X953.contains(part.substring(part.lastIndexOf('/')+1)) || suitsOn();
    }

    /**
     * modelHitboxesSuits (true; false: X953): a shot on an NTM suit's own model is a shot in the part its piece covers:
     * the chest's (its collar, its breastplate) the body, the arms' (the shoulder pads, the sleeves) and the legs' and
     * boots' the limb. The suit stands off the body further than the zones grow: its collar and shoulder pads were the
     * head, its arms and legs the body (a bot in T-51: a quarter of the shots on the suit in the wrong part)
     */
    static boolean suitsOn() {
        return ReaimTimes.flag("modelHitboxesSuits",true);
    }

    static boolean helmetsOn() {
        return ReaimTimes.flag("modelHitboxesHelmet",true);
    }

    // what is worn, the armour of it: a helmet stays, a block or a skull on the head does not
    /**
     * what is worn less the armour caught as a layer's draws: the head's piece takes the helmet's growth, a piece on
     * the body or a limb the chest's, legs' and boots'; a skull or a block on the head stays
     */
    static WornGear.Worn unarmoured(WornGear.Worn worn,List<ModelBox> boxes) {
        boolean head=false,rest=false;
        for(var b:boxes) if(armourPiece(b.part())) { if(armourPartZone(b.part())==Zone.HEAD) head=true;else rest=true; }
        if(!head && !rest) return worn;
        return new WornGear.Worn(head && worn.head()==WornGear.Head.ARMOR?WornGear.Head.NONE:worn.head(),
                worn.chest() && !rest,worn.legs() && !rest,worn.feet() && !rest);
    }
    static WornGear.Worn armour(WornGear.Worn worn) {
        return worn.head()==WornGear.Head.ARMOR || worn.head()==WornGear.Head.NONE?worn
                :new WornGear.Worn(WornGear.Head.NONE,worn.chest(),worn.legs(),worn.feet());
    }
    }

    // ---- the names the platforms give

    static final String[] PREFIX = {"", "root/", "mesh/", "mesh/root/", "mesh/a/", "root/body/", "x/armor/draws/0/",
            "root/armor/slots/1/draws/0/tree/root/"};
    static final String[] NAME = {"head", "hat", "body", "jacket", "right_arm", "left_arm", "right_leg", "left_leg",
            "right_sleeve", "forearm", "shin", "tail", "Helmet", "Head", "Eyes", "Lamps", "Light", "Chest", "Body", "Jetpack",
            "Fan", "Glow", "Cassette", "LeftArm", "RightArm", "LeftLeg", "RightLeg", "LeftBoot", "RightBoot", "LeftFoot",
            "RightFoot", "Wing", "", "armor", "draws", "tree", "wornHead"};
    static final String[] SUFFIX = {"", "/armor/draws/0", "/armor/x", "/draws/1", "/armor/slots/0/draws/2/tree/root/head",
            "/tree/", "/armor/", "/wornHead/draws/0"};
    /** what a pose's boxes are mostly named */
    static final String[] PICK = {"mesh/Helmet", "mesh/Head", "mesh/Chest", "mesh/LeftArm", "mesh/LeftLeg", "mesh/RightBoot",
            "mesh/Eyes", "mesh/Lamps", "mesh/Jetpack", "root/head/armor/draws/0", "root/body/armor/draws/0",
            "root/right_leg/armor/draws/0", "root/left_arm/forearm/armor/draws/0", "x/armor/slots/0/draws/0/tree/root/head",
            "x/armor/slots/2/draws/0/tree/root/right_leg/shin", "root/head/wornHead/draws/0", "root/head", "root/head/hat",
            "root/body", "root/right_arm", "root/left_arm", "root/right_leg", "root/left_leg"};

    static String part(Random r) {
        StringBuilder b = new StringBuilder(PREFIX[r.nextInt(PREFIX.length)]);
        int n = 1 + r.nextInt(3);
        for (int i = 0; i < n; i++) {
            if (i > 0) b.append('/');
            b.append(NAME[r.nextInt(NAME.length)]);
        }
        return b.append(SUFFIX[r.nextInt(SUFFIX.length)]).toString();
    }

    // every prefix, name and suffix, and random paths of up to three names
    static List<String> parts(Random r) {
        List<String> out = new ArrayList<>(List.of(PICK));
        for (String p : PREFIX) for (String n : NAME) for (String s : SUFFIX) out.add(p + n + s);
        for (int i = 0; i < 20000; i++) out.add(part(r));
        return out;
    }

    // ---- comparing

    interface Call {
        Object get();
    }

    // a call's result as text ("<cover>|<detail>": the cover is counted), or what it threw
    static String run(Call c) {
        try {
            Object o = c.get();
            return o instanceof Enum<?> e ? "zone " + e.name() : String.valueOf(o);
        } catch (RuntimeException e) {
            return "threw " + e.getClass().getName();
        }
    }

    static final Map<String, Integer> SEEN = new TreeMap<>();

    static void same(String fn, Supplier<String> what, Call old, Call now) {
        String a = run(old), b = run(now);
        if (!a.equals(b)) fail(fn + " " + what.get() + ": old " + a + ", new " + b);
        int bar = a.indexOf('|');
        SEEN.merge(fn + " " + (bar < 0 ? a : a.substring(0, bar)), 1, Integer::sum);
    }

    static void seen(String... keys) {
        for (String k : keys) {
            int at = k.lastIndexOf(' ');
            String key = k.substring(0, at);
            int least = Integer.parseInt(k.substring(at + 1));
            assertTrue(SEEN.getOrDefault(key, 0) >= least, key + ": " + SEEN.get(key) + " < " + least + " in " + SEEN);
        }
    }

    static void unread() {
        ServerSettings.useRemote(new ServerSettings.Snapshot("", Map.of("modelHitboxesSuits", "x", "modelHitboxesHelmet", "x"), Map.of(), ""));
    }

    // the settings' cache of numbers emptied: a default read by the one is not the other's
    static Object fresh(Call c) {
        try {
            java.lang.reflect.Field f = ReaimTimes.class.getDeclaredField("NUMBERS");
            f.setAccessible(true);
            ((Map<?, ?>) f.get(null)).clear();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        return c.get();
    }

    @Test
    void namesAsBefore() {
        SEEN.clear();
        Random r = new Random(5);
        List<String> parts = parts(r);
        boolean[][] worn = new boolean[16][];
        for (int m = 0; m < 16; m++) worn[m] = new boolean[] {(m & 1) != 0, (m & 2) != 0, (m & 4) != 0, (m & 8) != 0};
        // the four settings sent, then one that is no number: their defaults
        for (int f = 0; f < 5; f++) {
            boolean suits = (f & 1) != 0, helmets = (f & 2) != 0;
            if (f < 4) flags(suits, helmets);
            else unread();
            int at = f;
            for (String p : parts) {
                if (f == 0) {
                    same("armourPiece", () -> p, () -> Old.armourPiece(p), () -> ModelHitZones.armourPiece(p));
                    same("armourPartZone", () -> p, () -> Old.armourPartZone(p), () -> ModelHitZones.armourPartZone(p));
                    same("suitSlot", () -> p, () -> Old.suitSlot(p), () -> ModelHitZones.suitSlot(p));
                    same("suitZone", () -> p, () -> Old.suitZone(p), () -> ModelHitZones.suitZone(p));
                    for (boolean[] w : worn)
                        same("suitPiece", () -> p + " " + Arrays.toString(w), () -> Old.suitPiece(w, p), () -> ModelHitZones.suitPiece(w, p));
                }
                for (boolean h : new boolean[] {false, true})
                    same("helmet", () -> p + " " + h + " flags " + at, () -> Old.helmet(h, p), () -> ModelHitZones.helmet(h, p));
            }
            same("suitsOn", () -> "flags " + at, () -> fresh(Old::suitsOn), () -> fresh(ModelHitZones::suitsOn));
            same("helmetsOn", () -> "flags " + at, () -> fresh(Old::helmetsOn), () -> fresh(ModelHitZones::helmetsOn));
        }
        System.out.println("ModelHitZonesSameTest names: " + SEEN);
        seen("armourPiece true 100", "armourPiece false 100", "armourPartZone zone HEAD 50", "armourPartZone zone LIMB 50",
                "armourPartZone zone BODY 50", "armourPartZone threw java.lang.StringIndexOutOfBoundsException 50",
                "suitSlot 0 30", "suitSlot 1 30", "suitSlot 2 30", "suitSlot 3 30", "suitSlot -1 50", "suitZone zone HEAD 50",
                "suitZone zone LIMB 50", "suitZone zone BODY 50", "suitZone null 50", "suitPiece zone HEAD 50",
                "suitPiece zone LIMB 50", "suitPiece zone BODY 50", "suitPiece null 50", "helmet true 100", "helmet false 100",
                "suitsOn true 2", "suitsOn false 2", "helmetsOn true 2", "helmetsOn false 2");
    }

    // ---- what is worn

    static final WornGear.Head[] HEADS = WornGear.Head.values();

    static WornGear.Worn worn(Random r) {
        return r.nextInt(8) == 0 ? WornGear.Worn.NOTHING
                : new WornGear.Worn(HEADS[r.nextInt(HEADS.length)], r.nextBoolean(), r.nextBoolean(), r.nextBoolean());
    }

    static List<ModelBox> named(Random r, List<String> parts, int most) {
        int n = r.nextInt(most + 1);
        List<ModelBox> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++)
            out.add(new ModelBox(r.nextInt(3) > 0 ? PICK[r.nextInt(PICK.length)] : parts.get(r.nextInt(parts.size())), 0, 0, 0,
                    1, 0, 0, 0, 1, 0, 0, 0, 1));
        return out;
    }

    // the worn returned: the very one given, NOTHING, or a new one
    static String told(WornGear.Worn out, WornGear.Worn in) {
        return (out == in ? "same" : out == WornGear.Worn.NOTHING ? "nothing" : "new") + "|" + out;
    }

    static String names(List<ModelBox> boxes) {
        return boxes.stream().map(ModelBox::part).toList().toString();
    }

    @Test
    void wornAsBefore() {
        SEEN.clear();
        Random r = new Random(9);
        List<String> parts = parts(r);
        for (int f = 0; f < 5; f++) {
            int at = f;
            if (f < 4) flags((f & 1) != 0, (f & 2) != 0);
            else unread();
            for (int k = 0; k < 40000; k++) {
                WornGear.Worn w = worn(r);
                List<ModelBox> b = named(r, parts, 6);
                int m = r.nextInt(20);
                boolean[] ntm = m >= 16 ? (m == 16 ? new boolean[4] : null)
                        : new boolean[] {(m & 1) != 0, (m & 2) != 0, (m & 4) != 0, (m & 8) != 0};
                // none worn: each side's own shared array of falses
                boolean[] no = ntm == null ? Old.NONE_WORN : ntm, nn = ntm == null ? ModelHitZones.NONE_WORN : ntm;
                Supplier<String> what = () -> w + " " + names(b) + " " + Arrays.toString(no) + " flags " + at;
                same("unsuited", what, () -> told(Old.unsuited(w, no, b), w), () -> told(ModelHitZones.unsuited(w, nn, b), w));
                if (f == 0) {
                    same("drawn", what, () -> told(Old.drawn(w, b), w), () -> told(ModelHitZones.drawn(w, b), w));
                    same("unarmoured", what, () -> told(Old.unarmoured(w, b), w), () -> told(ModelHitZones.unarmoured(w, b), w));
                    same("armour", what, () -> told(Old.armour(w), w), () -> told(ModelHitZones.armour(w), w));
                }
            }
        }
        System.out.println("ModelHitZonesSameTest worn: " + SEEN);
        seen("unsuited same 1000", "unsuited new 1000", "drawn same 500", "drawn nothing 500", "drawn new 500",
                "unarmoured same 500", "unarmoured new 500", "armour same 500", "armour new 500");
    }

    // ---- points

    static final ModelMesh MESH = ModelMesh.register(new ModelMesh(new float[] {
            0, 0, 0, 0, 1, 0, 1, 0, 0,
            0, 0, 0, 1, 0, 0, 0, 0, 1,
            0, 0, 0, 0, 0, 1, 0, 1, 0,
            1, 0, 0, 0, 1, 0, 0, 0, 1}));

    static double edge(Random r) {
        return r.nextInt(4) == 0 ? 1 / 16.0 * (1 + r.nextInt(12)) : 0.05 + r.nextDouble() * 1.5;
    }

    // a box straight, turned (about y, then x), skewed, or flat, tiny, NaN; at times a mesh's
    static ModelBox box(Random r, String name) {
        int kind = r.nextInt(12);
        double x = (r.nextDouble() - .5) * 2, y = (r.nextDouble() - .5) * 2, z = (r.nextDouble() - .5) * 2;
        double a = edge(r), b = edge(r), c = edge(r);
        double[] u, v, w;
        if (kind < 4) {
            u = new double[] {a, 0, 0};
            v = new double[] {0, b, 0};
            w = new double[] {0, 0, c};
        } else if (kind < 8) {
            double yaw = r.nextDouble() * 2 * Math.PI, pitch = (r.nextDouble() - .5) * Math.PI;
            double cy = Math.cos(yaw), sy = Math.sin(yaw), cp = Math.cos(pitch), sp = Math.sin(pitch);
            // R = Ry(yaw) * Rx(pitch), columns times the lengths
            u = new double[] {cy * a, 0, -sy * a};
            v = new double[] {sy * sp * b, cp * b, cy * sp * b};
            w = new double[] {sy * cp * c, -sp * c, cy * cp * c};
        } else if (kind < 10) {
            u = new double[] {r.nextGaussian(), r.nextGaussian(), r.nextGaussian()};
            v = new double[] {r.nextGaussian(), r.nextGaussian(), r.nextGaussian()};
            w = new double[] {r.nextGaussian(), r.nextGaussian(), r.nextGaussian()};
        } else {
            u = new double[] {a, 0, 0};
            v = new double[] {0, b, 0};
            w = new double[] {0, 0, c};
            switch (r.nextInt(5)) {
                case 4 -> { u = new double[] {5e-4, 0, 0}; v = new double[] {0, 5e-4, 0}; w = new double[] {0, 0, 5e-4}; }
                case 0 -> w = new double[] {0, 0, 0};
                case 1 -> v = new double[] {u[0] * 2, 0, 0};
                case 2 -> { u = new double[] {1e-5, 0, 0}; v = new double[] {0, 1e-5, 0}; w = new double[] {0, 0, 1e-5}; }
                default -> w = new double[] {0, Double.NaN, c};
            }
        }
        ModelBox m = new ModelBox(name, x, y, z, u[0], u[1], u[2], v[0], v[1], v[2], w[0], w[1], w[2]);
        return r.nextInt(10) == 0 ? m.withMesh(MESH.id()) : m;
    }

    // a point by the box's own frame: on a face, a corner, inside, out, a hair off a face
    static double[] point(Random r, ModelBox b) {
        double[] f = new double[3];
        for (int i = 0; i < 3; i++)
            f[i] = switch (r.nextInt(7)) {
                case 0 -> 0;
                case 1 -> 1;
                case 2 -> -0.2 + r.nextDouble() * 1.4;
                case 3 -> r.nextDouble();
                case 4 -> (r.nextDouble() - .5) * 2e-3;
                case 5 -> 1 + (r.nextDouble() - .5) * 2e-3;
                default -> 0.5;
            };
        return new double[] {b.x() + f[0] * b.ux() + f[1] * b.vx() + f[2] * b.wx(),
                b.y() + f[0] * b.uy() + f[1] * b.vy() + f[2] * b.wy(),
                b.z() + f[0] * b.uz() + f[1] * b.vz() + f[2] * b.wz()};
    }

    static String bits(double d) {
        String cover = d == Double.POSITIVE_INFINITY ? "inf" : Double.isNaN(d) ? "nan" : d == 0 ? "zero"
                : d < 0 ? "below" : d < 1.0 / 16 / 50 ? "face" : d < 1.0 / 16 / 8 ? "part" : "off";
        return cover + "|" + Double.doubleToRawLongBits(d);
    }

    static String index(List<ModelBox> boxes, ModelBox b) {
        if (b == null) return "null";
        for (int i = 0; i < boxes.size(); i++) if (boxes.get(i) == b) return "box|" + i;
        return "other";
    }

    @Test
    void pointsAsBefore() {
        SEEN.clear();
        Random r = new Random(13);
        List<String> parts = parts(r);
        for (int k = 0; k < 150000; k++) {
            int n = 1 + r.nextInt(5);
            List<ModelBox> boxes = new ArrayList<>(n);
            for (int i = 0; i < n; i++) boxes.add(box(r, r.nextInt(4) > 0 ? PICK[r.nextInt(PICK.length)] : parts.get(r.nextInt(parts.size()))));
            if (r.nextInt(3) == 0) {
                ModelBox o = boxes.get(r.nextInt(n));
                boxes.add(r.nextInt(n + 1), new ModelBox(PICK[r.nextInt(PICK.length)], o.x(), o.y(), o.z(), o.ux(), o.uy(), o.uz(),
                        o.vx(), o.vy(), o.vz(), o.wx(), o.wy(), o.wz()));
            }
            double[] p = point(r, boxes.get(r.nextInt(boxes.size())));
            Vec3 v = new Vec3(p[0], p[1], p[2]);
            Supplier<String> what = () -> boxes + " " + Arrays.toString(p);
            for (ModelBox b : boxes)
                same("surface", () -> b + " " + Arrays.toString(p), () -> bits(Old.surface(b, v)), () -> bits(ModelHitZones.surface(b, p[0], p[1], p[2])));
            same("armourZone", what, () -> Old.armourZone(boxes, v), () -> ModelHitZones.armourZone(boxes, p[0], p[1], p[2]));
            same("partAt", what, () -> index(boxes, Old.partAt(boxes, v)), () -> index(boxes, ModelHitZones.partAt(boxes, p[0], p[1], p[2])));
        }
        System.out.println("ModelHitZonesSameTest points: " + SEEN);
        seen("surface inf 1000", "surface zero 1000", "surface face 1000", "surface part 500", "surface off 10000",
                "surface nan 20", "armourZone zone HEAD 500", "armourZone zone LIMB 500", "armourZone zone BODY 500",
                "armourZone null 10000", "partAt box 10000", "partAt null 10000");
    }

    // ---- bytes, interpreted

    /**
     * What each call allocates, old and new by turns on the same inputs, in a JVM of its own with -Xint: no more than
     * before. The old points' Vec3 is made before the count (26.2's callers have it); the new takes its three doubles.
     */
    @Test
    void allocatesNoMore() throws Exception {
        String jvm = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(jvm, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        String[] line = out.trim().split("\\n");
        String[] old = line[line.length - 2].split(" "), now = line[line.length - 1].split(" ");
        System.out.println("ModelHitZonesSameTest: bytes interpreted (surface, armourZone, partAt, names, worn; steps left out): old "
                + String.join(" ", old) + ", new " + String.join(" ", now));
        // the last number: the steps left out (ReaimTimes looked at its file in them), at most 1 % of the 20000
        assertTrue(Long.parseLong(old[old.length - 1]) <= 200, "steps left out " + old[old.length - 1]);
        for (int i = 0; i < old.length - 1; i++)
            assertTrue(Long.parseLong(now[i]) <= Long.parseLong(old[i]), "call " + i + ": " + old[i] + " -> " + now[i]);
    }

    static final class Alloc {
        static final com.sun.management.ThreadMXBean BEAN = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        static final java.lang.reflect.Field POLL, STAMP, NUMBERS_STAMP;

        static {
            try {
                POLL = ReaimTimes.class.getDeclaredField("lastPoll");
                STAMP = ReaimTimes.class.getDeclaredField("stamp");
                NUMBERS_STAMP = ReaimTimes.class.getDeclaredField("numbersStamp");
                POLL.setAccessible(true);
                STAMP.setAccessible(true);
                NUMBERS_STAMP.setAccessible(true);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        public static void main(String[] args) throws Exception {
            run();
            String[] out = run();
            System.out.println(out[0]);
            System.out.println(out[1]);
        }

        static long at() {
            return BEAN.getThreadAllocatedBytes(Thread.currentThread().getId());
        }

        // ReaimTimes keeps the numbers read since the settings last changed: made stale before each side's step, both
        // fill it alike; a step either side of which it looked at its file (once a second of the clock) is left out
        static void stale() throws IllegalAccessException {
            NUMBERS_STAMP.setLong(null, STAMP.getLong(null) - 1);
        }

        static long poll() throws IllegalAccessException {
            return POLL.getLong(null);
        }

        static String[] run() throws Exception {
            Random r = new Random(21);
            List<String> parts = parts(r);
            long[] old = new long[5], now = new long[5];
            int left = 0;
            flags(true, true);
            for (int k = 0; k < 20000; k++) {
                int fl = k % 4;
                if (k % 500 == 0) flags((fl & 1) != 0, (fl & 2) != 0);
                List<ModelBox> boxes = new ArrayList<>();
                for (int i = 0, n = 1 + r.nextInt(5); i < n; i++) boxes.add(box(r, PICK[r.nextInt(PICK.length)]));
                double[] p = point(r, boxes.get(r.nextInt(boxes.size())));
                Vec3 v = new Vec3(p[0], p[1], p[2]);
                String part = r.nextInt(3) > 0 ? PICK[r.nextInt(PICK.length)] : parts.get(r.nextInt(parts.size()));
                boolean[] worn = {r.nextBoolean(), r.nextBoolean(), r.nextBoolean(), r.nextBoolean()};
                WornGear.Worn w = worn(r);
                List<ModelBox> named = named(r, parts, 6);
                long[] so = new long[5], sn = new long[5];
                long p0 = poll();
                for (int side = 0; side < 2; side++) {
                    long[] s = side == 0 ? so : sn;
                    stale();
                    long b = at();
                    if (side == 0) for (ModelBox x : boxes) Old.surface(x, v);
                    else for (ModelBox x : boxes) ModelHitZones.surface(x, p[0], p[1], p[2]);
                    s[0] += at() - b;
                    b = at();
                    if (side == 0) Old.armourZone(boxes, v);
                    else ModelHitZones.armourZone(boxes, p[0], p[1], p[2]);
                    s[1] += at() - b;
                    b = at();
                    if (side == 0) Old.partAt(boxes, v);
                    else ModelHitZones.partAt(boxes, p[0], p[1], p[2]);
                    s[2] += at() - b;
                    b = at();
                    if (side == 0) {
                        Old.armourPiece(part);
                        if (part.contains("/armor/") || part.contains("/tree/")) Old.armourPartZone(part);
                        Old.suitSlot(part);
                        Old.suitZone(part);
                        Old.suitPiece(worn, part);
                        Old.helmet(worn[0], part);
                    } else {
                        ModelHitZones.armourPiece(part);
                        if (part.contains("/armor/") || part.contains("/tree/")) ModelHitZones.armourPartZone(part);
                        ModelHitZones.suitSlot(part);
                        ModelHitZones.suitZone(part);
                        ModelHitZones.suitPiece(worn, part);
                        ModelHitZones.helmet(worn[0], part);
                    }
                    s[3] += at() - b;
                    stale();
                    b = at();
                    if (side == 0) {
                        Old.unsuited(w, worn, named);
                        Old.drawn(w, named);
                        Old.unarmoured(w, named);
                        Old.armour(w);
                    } else {
                        ModelHitZones.unsuited(w, worn, named);
                        ModelHitZones.drawn(w, named);
                        ModelHitZones.unarmoured(w, named);
                        ModelHitZones.armour(w);
                    }
                    s[4] += at() - b;
                }
                if (poll() != p0) {
                    left++;
                    continue;
                }
                for (int i = 0; i < 5; i++) {
                    old[i] += so[i];
                    now[i] += sn[i];
                }
            }
            ServerSettings.useRemote(null);
            StringBuilder a = new StringBuilder(), b = new StringBuilder();
            for (int i = 0; i < 5; i++) {
                a.append(old[i]).append(' ');
                b.append(now[i]).append(' ');
            }
            return new String[] {a.append(left).toString(), b.append(left).toString()};
        }
    }
}
