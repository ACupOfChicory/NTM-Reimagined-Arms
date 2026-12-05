package acup.gunfeel.ai;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.CoreServices;
import acup.gunfeel.GameRandom;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.NtmGuns;

/**
 * A mob's role by the gun in its hand, what core decides of it: an automatic that fires fast, a real bullet (not a
 * laser) and a big magazine makes a base of fire (AiRole.BASE in 26.2; the rest of the roles, the grenadier's and the
 * marksman's, are 26.2's still).
 */
public final class AiRoleBase {
    private static final NtmGuns GUNS = CoreServices.load(NtmGuns.class, NtmGuns.NONE);

    interface Staff<B> {
        @Nullable B bot(Object mob);
        @Nullable AiRole assigned(B bot);
        void assigned(B bot, @Nullable AiRole role);
        void stored(B bot, @Nullable String word);
        @Nullable String stored(B bot);
        boolean supplyOn();
        float supplyShare();
        boolean medicOn();
        float medicShare();
        Object hand(B bot);
        Body body(B bot);
        boolean gunChanged(B bot, Object hand);
        AiRole role(B bot);
        void role(B bot, AiRole role);
        boolean isGun(Object hand);
        boolean base(Body body);
        boolean shell(Object hand);
        boolean scoped(Object hand);
    }

    /** a role by word for this mob, kept on it (null: by its gun again) */
    static <B> void assign(Staff<B> staff, B bot, @Nullable AiRole role) {
        staff.assigned(bot, role);
        staff.stored(bot, role == null ? null : role.word());
    }

    /** the role kept on the mob, when it comes back into the world */
    static <B> void restore(Staff<B> staff, B bot) {
        String word = staff.stored(bot);
        staff.assigned(bot, word == null ? null : AiRole.named(word));
    }

    /**
     * The roles dealt among mobs spawned by number with no role named (the owner, 2026-11-14): each is a supplier
     * with the share aiSupplyShare, else a medic with the share aiMedicShare, by chance, each on its own; no most to a
     * squad, there may be none or several. The rest go by their guns. How many were made {suppliers, medics}.
     */
    static <B> int[] deal(Staff<B> staff, List<?> mobs, GameRandom rng) {
        int[] dealt = new int[2];
        if (!AiRole.on() || mobs.size() < AiRole.DEAL_FROM) return dealt;
        float supply = staff.supplyOn() ? staff.supplyShare() : 0F, medic = staff.medicOn() ? staff.medicShare() : 0F;
        for (Object m : mobs) {
            B b = staff.bot(m);
            if (b == null || staff.assigned(b) != null) continue;
            float r = rng.nextFloat();
            if (r < supply) {
                assign(staff, b, AiRole.SUPPLIER);
                dealt[0]++;
            } else if (r < supply + medic) {
                assign(staff, b, AiRole.MEDIC);
                dealt[1]++;
            }
        }
        return dealt;
    }

    /** what it is to its squad: the role it was given by word, else the one its gun makes it */
    static <B> AiRole of(Staff<B> staff, B bot) {
        if (!AiRole.on()) return AiRole.RIFLE;
        if (staff.assigned(bot) != null) return staff.assigned(bot);
        Object stack = staff.hand(bot);
        if (staff.gunChanged(bot, stack)) {
            staff.role(bot, by(staff, staff.body(bot), stack));
        }
        return staff.role(bot);
    }

    /** the role the gun in its main hand makes ({@code stack}, the one there) */
    static <B> AiRole by(Staff<B> staff, Body body, Object stack) {
        if (!staff.isGun(stack)) return AiRole.RIFLE;
        if (staff.base(body)) return AiRole.BASE;
        if (staff.shell(stack)) return AiRole.GRENADIER;
        return staff.scoped(stack) ? AiRole.MARKSMAN : AiRole.RIFLE;
    }

    /** the server setting: a base of fire's magazine from this many rounds */
    public static final String MAG_KEY = "aiBaseMagazine";
    static final int MAG = 40;
    /** a base of fire's gun fires at least this often, ticks a shot */
    static final int FAST = 4;

    private AiRoleBase() {
    }

    /**
     * The gun in its main hand (one of NTM's: the caller has seen it is) makes it a base of fire. A magazine that wants
     * an inventory does not.
     */
    public static boolean base(Body body) {
        return base(GUNS, body);
    }

    static boolean base(NtmGuns guns, Body body) {
        float[] t = new float[NtmGuns.T_COUNT];
        int capacity = guns.fireTraits(body, Body.MAIN_HAND, t);
        if (capacity == NtmGuns.NO_ROUNDS || t[NtmGuns.T_REFIRE] == 0F || t[NtmGuns.T_DELAY] > FAST) return false;
        if (t[NtmGuns.T_BULLET] == 0F || t[NtmGuns.T_VELOCITY] < 5F || t[NtmGuns.T_LASER] != 0F) return false;
        int need;
        try {
            need = Math.max(1, Math.round(ReaimTimes.number(MAG_KEY, MAG)));
        } catch (RuntimeException e) {
            return false;
        }
        return t[NtmGuns.T_SINGLE] == 0F || capacity >= need;
    }
}
