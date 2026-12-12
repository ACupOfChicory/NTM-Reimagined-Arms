package acup.gunfeel.ai;

import acup.gunfeel.McApi;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.GameRandoms;
import acup.gunfeel.host.Body;
import net.minecraft.world.item.ItemStack;

/**
 * A mob's role in the game (AiRole): by word, kept on the mob, dealt among mobs spawned by number, and worked out from
 * the gun in its hands.
 */
public final class AiRoles {
    private AiRoles() {
    }

    private static final AiRoleBase.Staff<AiBot> STAFF = new AiRoleBase.Staff<>() {
        @Override public AiBot bot(Object mob) { return AiBots.get((net.minecraft.world.entity.Mob) mob); }
        @Override public AiRole assigned(AiBot b) { return b.assigned; }
        @Override public void assigned(AiBot b, AiRole role) { b.assigned = role; }
        @Override public void stored(AiBot b, String word) {
            if (word == null) b.mob.getPersistentData().remove(AiRole.ROLE_KEY);
            else b.mob.getPersistentData().putString(AiRole.ROLE_KEY, word);
        }
        @Override public String stored(AiBot b) { return McApi.stringOr(b.mob.getPersistentData(), AiRole.ROLE_KEY, null); }
        @Override public boolean supplyOn() { return AiSupply.on(); }
        @Override public float supplyShare() { return AiSupply.share(); }
        @Override public boolean medicOn() { return AiMedic.on(); }
        @Override public float medicShare() { return AiMedic.share(); }
        @Override public Object hand(AiBot b) { return b.mob.getMainHandItem(); }
        @Override public Body body(AiBot b) { return b.gunner.body; }
        @Override public boolean gunChanged(AiBot b, Object hand) {
            ItemStack stack = (ItemStack) hand;
            if (stack.getItem() != b.roleFor) {
                b.roleFor = stack.getItem();
                return true;
            }
            return false;
        }
        @Override public AiRole role(AiBot b) { return b.role; }
        @Override public void role(AiBot b, AiRole role) { b.role = role; }
        @Override public boolean isGun(Object hand) { return ((ItemStack) hand).getItem() instanceof ItemGunBaseNT; }
        @Override public boolean base(Body body) { return AiRoleBase.base(body); }
        @Override public boolean shell(Object hand) { return AiGrenadier.shell((ItemStack) hand) != null; }
        @Override public boolean scoped(Object hand) { return acup.gunfeel.GunScope.scoped((ItemStack) hand); }
    };

    /** a role by word for this mob, kept on it (null: by its gun again) */
    static void assign(AiBot bot, @org.jspecify.annotations.Nullable AiRole role) {
        AiRoleBase.assign(STAFF, bot, role);
    }

    /** a role by word for this AI mob, from outside the package (the bench); nothing for a mob that is none or a word that is no role */
    public static void give(net.minecraft.world.entity.Mob mob, String word) {
        AiBot b = AiBots.get(mob);
        AiRole r = AiRole.named(word);
        if (b != null && r != null) assign(b, r);
    }

    /** the role kept on the mob, when it comes back into the world */
    static void restore(AiBot bot) {
        AiRoleBase.restore(STAFF, bot);
    }

    /**
     * The roles dealt among mobs spawned by number with no role named (the owner, 2026-11-14): each is a supplier
     * with the share aiSupplyShare, else a medic with the share aiMedicShare, by chance, each on its own; no most to a
     * squad, there may be none or several. The rest go by their guns. How many were made {suppliers, medics}.
     */
    static int[] deal(java.util.List<? extends net.minecraft.world.entity.Mob> mobs, net.minecraft.util.RandomSource rng) {
        return AiRoleBase.deal(STAFF, mobs, GameRandoms.of(rng));
    }

    /** what it is to its squad: the role it was given by word, else the one its gun makes it */
    static AiRole of(AiBot bot) {
        return AiRoleBase.of(STAFF, bot);
    }

    /** the role the gun in its main hand makes ({@code stack}, the one there) */
    static AiRole by(Body body, ItemStack stack) {
        return AiRoleBase.by(STAFF, body, stack);
    }
}
