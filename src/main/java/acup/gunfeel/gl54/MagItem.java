package acup.gunfeel.gl54;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//? if >=26 {
import net.minecraft.world.item.component.TooltipDisplay;
//?} else {
/*import net.minecraft.world.InteractionResultHolder;
*///?}

// The 20 mm magazine of the GL-54 (the ammunition itself: a magazine is a cartridge here). Its grenades are the data
// component MagContents; an empty one (gl54_mag_empty, stacks to 16) has none and is filled in NTM's ammo press. Name, bar
// and tooltip say the kind, what is left and for a mixed one the order.
public final class MagItem extends Item {
    private final boolean empty;

    public MagItem(Properties props, boolean empty) {
        super(props);
        this.empty = empty;
    }

    public static MagContents contents(ItemStack s) {
        MagContents c = s.get(Gl54Items.MAG_CONTENTS.get());
        return c == null ? MagContents.EMPTY : c;
    }

    // "Magazine 20 mm (HE)"; the kind's own name
    public static Component kindName(String kind) {
        return Component.translatable(GrenadeKind.MIXED.equals(kind) ? "item.ntmgunfeel.gl54_kind.mixed"
                : GrenadeKind.EMPTY.equals(kind) ? "item.ntmgunfeel.gl54_kind.empty"
                        : GrenadeKind.of(kind) != null ? GrenadeKind.of(kind).nameKey() : "item.ntmgunfeel.gl54_kind.unknown");
    }

    // a right click: the window of the magazine in hand (it stays in its slot, MagSession); sneaking, one magazine's grenades go
    // to the inventory
    @Override
    //? if >=26 {
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
    //?} else {
    /*public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResultHolder.success(held);
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.pass(held);
    *///?}
        if (player.isShiftKeyDown()) {
            // The game takes the stack back from the hand after use (ItemStack.use hands it over as the "transformed" stack), and
            // an emptied one wipes its slot: a grenade put there would be lost. So a lone magazine is never shrunk: it is
            // replaced in the hand by the empty one.
            Object empty = MagUnload.use(player.getInventory(), held);
            //? if >=26 {
            if (empty != null) return InteractionResult.SUCCESS.heldItemTransformedTo((ItemStack) empty);
            return InteractionResult.SUCCESS;
            //?} else {
            /*if (empty != null) return InteractionResultHolder.success((ItemStack) empty);
            return InteractionResultHolder.success(held);
            *///?}
        }
        // 40 is the offhand's inventory slot
        //? if >=26 {
        int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : 40;
        //?} else {
        /*int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : 40;
        *///?}
        MagSession<ItemStack> session = MagSession.open(MagStacks.OPS, MagStacks.slots(player.getInventory()), slot);
        if (session == null) {
            //? if >=26 {
            sp.sendOverlayMessage(Component.translatable("message.ntmgunfeel.gl54_mag_no_room"));
            return InteractionResult.SUCCESS;
            //?} else {
            /*sp.displayClientMessage(Component.translatable("message.ntmgunfeel.gl54_mag_no_room"), true);
            return InteractionResultHolder.success(held);
            *///?}
        }
        //? if >=26 {
        sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new MagMenu(id, inv, session), Component.translatable("item.ntmgunfeel.gl54_mag.window")));
        return InteractionResult.SUCCESS;
        //?} else {
        /*sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new MagMenu(id, inv, session), Component.translatable("item.ntmgunfeel.gl54_mag.window")));
        return InteractionResultHolder.success(held);
        *///?}
    }

    // into the inventory (merging into an identical stack), what does not fit at the player's feet
    public static void give(Player player, ItemStack stack) {
        MagUnload.give(player.getInventory(), stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("item.ntmgunfeel.gl54_mag", kindName(empty ? GrenadeKind.EMPTY : contents(stack).kind()));
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return MagLooks.barVisible(empty, contents(stack).size());
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return MagLooks.barWidth(contents(stack).size());
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return Mth.hsvToRgb(MagLooks.barHue(contents(stack).size()), 1F, 1F);
    }

    @Override
    @SuppressWarnings("deprecation")
    //? if >=26 {
    public void appendHoverText(ItemStack stack, TooltipContext ctx, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
    //?} else {
    /*public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        Consumer<Component> out = lines::add;
    *///?}
        if (empty) {
            out.accept(Component.translatable("item.ntmgunfeel.gl54_mag.empty").withColor(0xAAAAAA));
            return;
        }
        MagContents c = contents(stack);
        String kind = c.kind();
        out.accept(Component.translatable("item.ntmgunfeel.gl54_mag.left", c.size(), MagContents.CAPACITY).withColor(0xAAAAAA));
        if (GrenadeKind.MIXED.equals(kind)) {
            out.accept(Component.translatable("item.ntmgunfeel.gl54_mag.order").withColor(0xAAAAAA));
            MutableComponent line = Component.empty();
            boolean first = true;
            for (MagLooks.Run run : MagLooks.runs(c.rounds())) {
                if (!first) line.append(" ");
                line.append(Component.literal(run.text()).withColor(run.rgb()));
                first = false;
            }
            out.accept(line);
        } else if (GrenadeKind.of(kind) != null) {
            out.accept(kindName(kind).copy().withColor(GrenadeKind.of(kind).rgb));
            if (c.size() < MagContents.CAPACITY) out.accept(Component.translatable("item.ntmgunfeel.gl54_mag.pours").withColor(0x777777));
        }
    }
}
