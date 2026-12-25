package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

// The heads and limbs of the mobs 1.21.1 draws otherwise than 26.2 (ntmgunfeel-heads-version.json and -limbs-version.json
// of the node): each has its zones again on its 1.21.1 parts, by the labels a hit goes by (ModelHeads).
class VersionLabelsTest {
    private static final Set<String> HEADS=Set.of("hbm:entity_elder_one","hbm:entity_elder_one#baby","hbm:entity_fucc_a_ducc",
            "hbm:entity_fucc_a_ducc#baby","hbm:entity_ghost","minecraft:armadillo#baby","minecraft:axolotl#baby","minecraft:bogged",
            "minecraft:breeze","minecraft:camel","minecraft:camel#baby","minecraft:cat#baby","minecraft:cave_spider","minecraft:chicken",
            "minecraft:chicken#baby","minecraft:cow#baby","minecraft:donkey#baby","minecraft:drowned","minecraft:drowned#baby",
            "minecraft:enderman","minecraft:fox#baby","minecraft:goat","minecraft:goat#baby","minecraft:hoglin#baby","minecraft:horse#baby",
            "minecraft:husk#baby","minecraft:llama","minecraft:llama#baby","minecraft:mooshroom#baby","minecraft:mule#baby",
            "minecraft:ocelot#baby","minecraft:panda#baby","minecraft:phantom","minecraft:piglin#baby","minecraft:polar_bear",
            "minecraft:polar_bear#baby","minecraft:rabbit","minecraft:rabbit#baby","minecraft:sheep","minecraft:sheep#baby",
            "minecraft:skeleton_horse#baby","minecraft:sniffer#baby","minecraft:snow_golem","minecraft:spider","minecraft:stray",
            "minecraft:strider#baby","minecraft:trader_llama","minecraft:trader_llama#baby","minecraft:tropical_fish",
            "minecraft:villager#baby","minecraft:wandering_trader","minecraft:wandering_trader#baby","minecraft:warden","minecraft:wolf",
            "minecraft:wolf#baby","minecraft:zoglin#baby","minecraft:zombie#baby","minecraft:zombie_horse#baby",
            "minecraft:zombie_villager#baby","minecraft:zombified_piglin#baby");
    private static final Set<String> LIMBS=Set.of("minecraft:bogged","minecraft:cow#baby","minecraft:donkey#baby","minecraft:drowned",
            "minecraft:drowned#baby","minecraft:elder_guardian","minecraft:ender_dragon","minecraft:enderman","minecraft:evoker",
            "minecraft:horse#baby","minecraft:husk#baby","minecraft:illusioner","minecraft:mooshroom#baby","minecraft:mule#baby",
            "minecraft:panda#baby","minecraft:piglin#baby","minecraft:piglin_brute","minecraft:polar_bear#baby","minecraft:sheep",
            "minecraft:sheep#baby","minecraft:skeleton_horse#baby","minecraft:spider","minecraft:stray","minecraft:strider#baby",
            "minecraft:villager","minecraft:villager#baby","minecraft:vindicator","minecraft:wandering_trader","minecraft:warden",
            "minecraft:witch","minecraft:zombie#baby","minecraft:zombie_horse#baby","minecraft:zombie_villager",
            "minecraft:zombie_villager#baby","minecraft:zombified_piglin","minecraft:zombified_piglin#baby");

    private static JsonObject own(String resource) throws Exception {
        try(var in=VersionLabelsTest.class.getResourceAsStream(resource)) {
            assertNotNull(in,resource);
            return JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("profiles");
        }
    }
    // the mob as 1.21.1 draws it: the boxes its labels were made on
    private static List<ModelBox> drawn(JsonObject profile) {
        var out=new ArrayList<ModelBox>();
        for(var p:profile.getAsJsonArray("parts")) {
            var part=p.getAsJsonObject();var s=part.getAsJsonArray("size");var c=part.getAsJsonArray("center");
            double x=s.get(0).getAsDouble(),y=s.get(1).getAsDouble(),z=s.get(2).getAsDouble();
            out.add(new ModelBox(part.get("name").getAsString(),c.get(0).getAsDouble()-x/2,c.get(1).getAsDouble()-y/2,c.get(2).getAsDouble()-z/2,x,0,0,0,y,0,0,0,z));
        }
        return out;
    }
    private static void everyMobHasItsZones(Set<String> types,String resource,boolean limbs) throws Exception {
        var own=own(resource);
        assertEquals(new TreeSet<>(types),new TreeSet<>(own.keySet()),resource);
        var lost=new ArrayList<String>();
        for(var type:new TreeSet<>(types)) {
            var profile=own.getAsJsonObject(type);var boxes=drawn(profile);
            var found=limbs?ModelHeads.limbs(type,boxes,0):ModelHeads.resolve(type,boxes,0);
            var parts=new TreeSet<String>();for(var z:found.zones()) parts.add(z.box().part());
            var marked=new TreeSet<String>();
            for(var z:profile.getAsJsonArray("zones")) marked.add(boxes.get(z.getAsJsonObject().get("part").getAsInt()).part());
            if(!found.source().equals("dataset") || found.missing()!=0 || !parts.equals(marked)) lost.add(type+": "+found.source()+", "+parts+" of "+marked);
        }
        assertEquals(List.of(),lost,lost.size()+" of "+types.size()+" lost zones");
    }

    @Test void everyMobOf1211HasItsHead() throws Exception { everyMobHasItsZones(HEADS,"/ntmgunfeel-heads-version.json",false); }
    @Test void everyMobOf1211HasItsLimbs() throws Exception { everyMobHasItsZones(LIMBS,"/ntmgunfeel-limbs-version.json",true); }

    // both are marked on 1.21.1's models as on 26.2's
    @Test void theBatAndTheCyberCrabKeepTheirHeads() {
        for(var type:List.of("minecraft:bat","hbm:entity_cyber_crab")) {
            var profile=HeadProfiles.get(type);
            assertFalse(profile.none(),type);assertFalse(profile.zones().isEmpty(),type);
        }
    }
    // a villager's type and profession draw the robe again, each on the same place: however many are drawn, the zone is
    // found and goes on every one
    @Test void aLayerDrawnOverTheModelDoesNotHideTheZone() throws Exception {
        assertTrue(HeadProfiles.get("minecraft:zombie_villager").twins());
        var bank=HeadProfiles.loadBank("/ntmgunfeel-limbs.json",Path.of("config/none.json"),true);
        var profile=bank.get("minecraft:zombie_villager");var parts=drawn(own("/ntmgunfeel-limbs-version.json").getAsJsonObject("minecraft:zombie_villager"));
        for(var again:parts) {
            var boxes=new ArrayList<>(parts);boxes.add(again);
            var binding=HeadProfiles.bind(profile,boxes,0);
            assertEquals(0,binding.missing(),again.part());
            var zoned=binding.zones().stream().map(HeadProfiles.Zone::part).toList();
            assertEquals(zoned.contains(parts.indexOf(again)),zoned.contains(boxes.size()-1),again.part());
        }
    }
}
