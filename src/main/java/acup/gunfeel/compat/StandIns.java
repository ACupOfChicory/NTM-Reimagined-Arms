package acup.gunfeel.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import acup.gunfeel.gl54.Gl54Components;
import acup.gunfeel.gl54.GrenadeKind;
import acup.gunfeel.gl54.MagContents;
import acup.gunfeel.gl54.MagItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//? if >=26 {
import net.minecraft.world.item.component.TooltipDisplay;
//?}
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * The items of a system that is off (Compat) keep their place in the world: under each name nobody registered a plain
 * item that does nothing, and the components they hold, saved as the real ones save them. Without them the game does
 * not know the name in a saved inventory and drops the stack, for good: with the NTM that fits it was gone all the
 * same. Nothing here is NTM's: what the real items call in it may be what is missing.
 */
public final class StandIns {
    private StandIns() {
    }

    public static void register(IEventBus modBus) {
        // after the mod's own, and after NTM's (it is loaded before this mod): only what is still missing
        modBus.addListener(EventPriority.LOWEST, RegisterEvent.class, e -> {
            Registry<DataComponentType<?>> components = e.getRegistry(Registries.DATA_COMPONENT_TYPE);
            if (components != null) components(components);
            Registry<Item> items = e.getRegistry(Registries.ITEM);
            if (items != null) items(items);
        });
    }

    static void components(Registry<DataComponentType<?>> to) {
        component(to, Gl54Components.MAG, Gl54Components.mag());
        component(to, Gl54Components.GUN, Gl54Components.gun());
        component(to, Gl54Components.RANGE, Gl54Components.range());
        component(to, Gl54Components.OFFSET, Gl54Components.offset());
        component(to, Gl54Components.TARGET, Gl54Components.target());
    }

    private static void component(Registry<DataComponentType<?>> to, String name, DataComponentType<?> type) {
        Identifier id = Identifier.fromNamespaceAndPath(Compat.MOD_ID, name);
        if (!to.containsKey(id)) Registry.register(to, id, type);
    }

    static void items(Registry<Item> to) {
        List<String> made = new ArrayList<>();
        for (OwnItems.Own own : OwnItems.ALL) {
            Identifier id = Identifier.parse(own.id());
            if (to.containsKey(id)) continue;
            Registry.register(to, id, new StandIn(own, properties(own, id)));
            made.add(own.id());
        }
        if (!made.isEmpty()) HbmMixinPlugin.LOG.warn("Items of systems that are off stay in the world and do nothing: {}", String.join(", ", made));
    }

    private static Item.Properties properties(OwnItems.Own own, Identifier id) {
        //? if >=26 {
        return new Looks(look(own)).stacksTo(own.stack()).setId(ResourceKey.create(Registries.ITEM, id));
        //?} else {
        /*// an item is drawn there by the model of its name: StandInLooks puts look(own) in its place
        return new Item.Properties().stacksTo(own.stack());
        *///?}
    }

    // the item model it is drawn by: its own, but where that needs the system or NTM's gun renderer
    static Identifier look(OwnItems.Own own) {
        String model = own.name().equals(OwnItems.GUN) ? "gun_gl54_off" : own.name().equals(OwnItems.MAG) ? OwnItems.MAG_EMPTY
                : own.name().startsWith(OwnItems.GRENADE) ? "gl54_grenade_off" : null;
        return model == null ? Identifier.parse(own.id()) : Identifier.fromNamespaceAndPath(Compat.MOD_ID, model);
    }

    //? if >=26 {
    private static final class Looks extends Item.Properties {
        private final Identifier model;

        Looks(Identifier model) {
            this.model = model;
        }

        @Override
        public Identifier effectiveModel() {
            return model;
        }
    }
    //?}

    static final class StandIn extends Item {
        private final OwnItems.Own own;

        StandIn(OwnItems.Own own, Properties props) {
            super(props);
            this.own = own;
        }

        // as the real ones are called (MagItem, GrenadeItem)
        @Override
        public Component getName(ItemStack stack) {
            String name = own.name();
            if (name.startsWith(OwnItems.GRENADE)) return Component.translatable("item.ntmgunfeel.gl54_grenade", MagItem.kindName(name.substring(OwnItems.GRENADE.length())));
            if (name.equals(OwnItems.MAG_EMPTY)) return Component.translatable("item.ntmgunfeel.gl54_mag", MagItem.kindName(GrenadeKind.EMPTY));
            if (name.equals(OwnItems.MAG)) return Component.translatable("item.ntmgunfeel.gl54_mag", MagItem.kindName(held(stack).kind()));
            return super.getName(stack);
        }

        private static MagContents held(ItemStack stack) {
            Object c = net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(Identifier.fromNamespaceAndPath(Compat.MOD_ID, Gl54Components.MAG)).<Object>map(stack::get).orElse(null);
            return c instanceof MagContents m ? m : MagContents.EMPTY;
        }

        @Override
        @SuppressWarnings("deprecation")
        //? if >=26 {
        public void appendHoverText(ItemStack stack, TooltipContext ctx, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
        //?} else {
        /*public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
            Consumer<Component> out = lines::add;
        *///?}
            out.accept(Component.translatable("ntmgunfeel.compat.item_off").withStyle(ChatFormatting.GRAY));
        }
    }
}
