package acup.ntmarms;

import java.util.List;

/**
 * Where a shot on a model's hitbox lands, by what is worn (ModelHits keeps the poses and the game's types): a piece
 * of armour caught as a layer's draw is the part under it, an NTM suit's own groups the part their piece covers, a
 * helmet the head; what is worn less what is caught grows the zones (WornGear). Out of 26.2's ModelHits word for
 * word, but the points: three doubles for the game's Vec3.
 */
final class ModelHitZones {
    private ModelHitZones() {
    }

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

    /**
     * The part of the body an outer layer of a person's skin covers, by the part's name: the hat is the head, a sleeve
     * and a trouser leg the limb, the jacket the body; null for no such layer. 3D Skin Layers draws a layer by a mesh of
     * its own, "<part>/skin3d".
     */
    static Zone skinLayer(String part) {
        if(armourPiece(part)) return null;
        if(part.endsWith("/skin3d")) part=part.substring(0,part.length()-"/skin3d".length());
        return switch(WornGear.name(part)) {
            case "hat" -> Zone.HEAD;
            case "right_sleeve","left_sleeve","right_pants","left_pants" -> Zone.LIMB;
            case "jacket" -> Zone.BODY;
            default -> null;
        };
    }

    /**
     * how far a point lies off a box's surface, blocks: out of it, or in from its nearest face. The game's Vec3 sums
     * (dot, cross, subtract, length) written out in the same order: the same bits
     */
    static double surface(ModelBox b,double px,double py,double pz) {
        double ux=b.ux(),uy=b.uy(),uz=b.uz(),vx=b.vx(),vy=b.vy(),vz=b.vz(),wx=b.wx(),wy=b.wy(),wz=b.wz();
        // v.cross(w)
        double cx=vy*wz-vz*wy,cy=vz*wx-vx*wz,cz=vx*wy-vy*wx;
        double det=ux*cx+uy*cy+uz*cz;if(!Double.isFinite(det) || Math.abs(det)<1e-12) return Double.POSITIVE_INFINITY;
        // p.subtract(x, y, z): p.add(-x, -y, -z)
        double dx=px+-b.x(),dy=py+-b.y(),dz=pz+-b.z();
        double[] f={(dx*cx+dy*cy+dz*cz)/det,
                (ux*(dy*wz-dz*wy)+uy*(dz*wx-dx*wz)+uz*(dx*wy-dy*wx))/det,
                (ux*(vy*dz-vz*dy)+uy*(vz*dx-vx*dz)+uz*(vx*dy-vy*dx))/det},
                len={Math.sqrt(ux*ux+uy*uy+uz*uz),Math.sqrt(vx*vx+vy*vy+vz*vz),Math.sqrt(wx*wx+wy*wy+wz*wz)};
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
    static Zone armourZone(List<ModelBox> boxes,double x,double y,double z) {
        ModelBox best=null;double least=ON_FACE;
        for(var b:boxes) { double d=surface(b,x,y,z);if(d<least) { least=d;best=b; } }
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
    static ModelBox partAt(List<ModelBox> boxes,double x,double y,double z) {
        ModelBox best=null;double least=ON_PART;
        for(var b:boxes) {
            if(!b.containsPoint(x,y,z) && surface(b,x,y,z)>ON_PART) continue;
            for(int axis=0;axis<3;axis++) for(int sign=-1;sign<=1;sign+=2) {
                double dx=axis==0?sign*ON_PART:0,dy=axis==1?sign*ON_PART:0,dz=axis==2?sign*ON_PART:0;
                double t=b.clip(x-dx,y-dy,z-dz,x+dx,y+dy,z+dz);
                if(t<0) continue;
                double d=Math.abs(t-.5)*2*ON_PART;
                if(d<least) { least=d;best=b; }
            }
        }
        return best;
    }

    /**
     * A shot on a limb is on a leg, not an arm: by the nearest box of either, armour on it included. A model whose limbs
     * have other names (a mob's) has no legs here.
     */
    static boolean leg(List<ModelBox> boxes,double x,double y,double z) {
        boolean leg=false;double least=Double.POSITIVE_INFINITY;
        for(var b:boxes) {
            String part=b.part();int tree=part.indexOf("/tree/"),armor=part.indexOf("/armor/");
            String name=(tree>=0?part.substring(tree+6):armor>=0?part.substring(0,armor):part).toLowerCase(java.util.Locale.ROOT);
            name=name.substring(name.lastIndexOf('/')+1);
            boolean lower=name.contains("leg") || name.contains("shin") || name.contains("foot") || name.contains("boot");
            if(!lower && !name.contains("arm")) continue;
            // within the box or out of it, the nearest face of it
            double d=b.containsPoint(x,y,z)?0:surface(b,x,y,z);
            if(d<least) { least=d;leg=lower; }
        }
        return leg;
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

    static final boolean[] NONE_WORN=new boolean[4];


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
