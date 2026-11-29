package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class SprintHoldSameTest {
    @Test
    void randomTicksPressesReleasesAndRetries() {
        Random r = new Random(91512);
        SprintHold<SprintHoldOld.Item, SprintHoldOld.EnumKeybind> now = new SprintHold<>();
        SprintHoldOld old = new SprintHoldOld();
        SprintHoldOld.Player player = new SprintHoldOld.Player();
        player.id = new UUID(3, 7);
        SprintHoldOld.ItemStack stack = new SprintHoldOld.ItemStack();
        old.current = stack;
        SprintHoldOld.Item[] guns = {new SprintHoldOld.ItemGunBaseNT(), new SprintHoldOld.ItemGunBaseNT(), new SprintHoldOld.Item()};
        List<Integer> oldShots = new ArrayList<>(), newShots = new ArrayList<>();
        SprintHoldOld.Lego.fire = receiver -> {
            assertNull(old.STATES.get(player.id).key);
            oldShots.add(receiver);
        };
        SprintHold.Retry<SprintHoldOld.Item, SprintHoldOld.EnumKeybind, SprintHoldOld.ItemStack, SprintHoldOld.Player> retry = new SprintHold.Retry<>() {
            public SprintHoldOld.Item gun(SprintHoldOld.ItemStack stack) { return stack.getItem(); }
            public SprintHoldOld.Item validGun(SprintHoldOld.ItemStack stack) { return stack.getItem() instanceof SprintHoldOld.ItemGunBaseNT gun ? gun : null; }
            public boolean held(SprintHoldOld.ItemStack stack, int index, SprintHoldOld.EnumKeybind key) { return stack.held; }
            public boolean idle(SprintHoldOld.ItemStack stack, int index) { return stack.idle; }
            public void fire(SprintHoldOld.ItemStack stack, SprintHoldOld.Player player, SprintHoldOld.Item gun, int index, int receiver,
                    SprintHold.State<SprintHoldOld.Item, SprintHoldOld.EnumKeybind> state) {
                assertNull(now.state(player.id).key);
                newShots.add(receiver);
            }
        };
        stack.item = guns[0];
        for (int n=0;n<12000;n++) {
            switch (r.nextInt(6)) {
                case 0 -> {
                    player.tickCount += r.nextInt(4);
                    player.sprinting=r.nextBoolean(); player.crouching=r.nextBoolean();
                    stack.on=r.nextBoolean(); stack.max=r.nextFloat()*.5F;
                    old.tick(stack,player);
                    var s=now.tick(player.id);
                    if (s.next(player.tickCount)) {
                        if (!stack.on) now.disabled(s);
                        else s.advance(player.isSprinting()&&!player.isCrouching(),stack.max);
                    }
                }
                case 1 -> {
                    SprintHoldOld.EnumKeybind key = r.nextInt(4)==0 ? null : SprintHoldOld.EnumKeybind.values()[r.nextInt(3)];
                    old.pressing=key; now.pressing(key);
                    int index=r.nextInt(3), receiver=r.nextInt(5);
                    boolean expected=old.allowClick(stack,new SprintHoldOld.ItemGunBaseNT.LambdaContext(null,player,null,index),receiver);
                    boolean actual=true;
                    if (now.pressed(SprintHoldOld.EnumKeybind.GUN_PRIMARY,SprintHoldOld.EnumKeybind.GUN_SECONDARY)
                            && stack.on && now.blocked(player.id)) {
                        var s=now.state(player.id);
                        now.gun(s,stack.getItem()); now.index(s,index);
                        actual=now.allowClick(s,receiver);
                    }
                    assertEquals(expected,actual);
                }
                case 2 -> { stack.held=r.nextBoolean(); stack.idle=r.nextBoolean(); }
                case 3 -> { old.retry(stack,player); now.retry(now.state(player.id),stack,player,retry); }
                case 4 -> stack.item=guns[r.nextInt(guns.length)];
                case 5 -> {
                    old.pressing=null; now.pressing(null);
                    assertEquals(old.blocked(player,stack),stack.on&&now.blocked(player.id));
                }
            }
            var a=old.STATES.get(player.id); var b=now.state(player.id);
            assertEquals(a==null,b==null);
            if(a!=null) {
                ArmRestSameTest.bits(a.time,b.time); assertEquals(a.tick,b.tick);
                assertSame(a.gun,b.gun); assertEquals(a.index,b.index); assertEquals(a.receiver,b.receiver); assertSame(a.key,b.key);
            }
            assertEquals(oldShots,newShots);
        }
        assertFalse(newShots.isEmpty());
    }
}
