package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

// A version's own head and limb labels over the shared bank (HeadProfiles.versionBank); without them the shared bank as
// its file has it.
class VersionBankTest {
    private static final Path NO_FILE=Path.of("config/none.json");
    private static final List<String> BANKS=List.of("/ntmgunfeel-heads.json","/ntmgunfeel-limbs.json");

    private static String mob(String type,String part) {
        return "\""+type+"\":{\"none\":false,\"parts\":[{\"name\":\""+part+"\",\"size\":[1,1,1],\"shape\":\"0\",\"center\":[0,0,0]}],"
                +"\"zones\":[{\"part\":0,\"group\":1,\"planes\":[]}]}";
    }
    private static Function<String,InputStream> resources(Map<String,String> files) {
        return name->files.containsKey(name)?new ByteArrayInputStream(files.get(name).getBytes(StandardCharsets.UTF_8)):null;
    }
    private static String bank(String... mobs) { return "{\"schema\":1,\"profiles\":{"+String.join(",",mobs)+"}}"; }

    @Test void aVersionsLabelsReplaceTheSharedOnesOfTheirTypes() {
        var files=resources(Map.of("/bank.json",bank(mob("a:goat","root/head"),mob("a:cow","root/head")),
                "/bank-version.json",bank(mob("a:goat","root/head/nose"),mob("a:spirit","root/cube"),"\"a:slime\":{\"none\":true}")));
        var read=HeadProfiles.loadBank(files,"/bank.json",NO_FILE,true);
        assertEquals("root/head/nose",read.get("a:goat").parts().getFirst().name(),"the version's own label is read after the shared one");
        assertEquals("root/head",read.get("a:cow").parts().getFirst().name());
        assertEquals("root/cube",read.get("a:spirit").parts().getFirst().name());
        assertTrue(read.get("a:slime").none());
        assertEquals(4,read.size());
    }
    // a layer that draws the model again (1.21.1's zombie villager: its type's robe, its profession's) gives boxes of one
    // name in one place: with "twins" they are one place for the zone, which goes on each; without, a guess between two
    @Test void boxesDrawnTwiceInOnePlaceAreNoRivals() {
        var leg=box("root/leg",0);var robe=box("root/body",.5);var body=box("root/body",2);
        var own=bank(profile("a:villager",leg,body,robe,robe)).replace("\"schema\":1","\"schema\":1,\"twins\":true");
        var twins=HeadProfiles.loadBank(resources(Map.of("/bank.json",bank(),"/bank-version.json",own)),"/bank.json",NO_FILE,true).get("a:villager");
        var plain=HeadProfiles.loadBank(resources(Map.of("/bank.json",own)),"/bank.json",NO_FILE,true).get("a:villager");
        assertTrue(twins.twins());assertFalse(plain.twins(),"the shared bank never takes the rule");
        for(int robes=1;robes<=3;robes++) {
            var boxes=new ArrayList<>(List.of(leg,body));for(int i=0;i<robes;i++) boxes.add(robe);
            var binding=HeadProfiles.bind(twins,boxes,0);
            assertEquals(0,binding.missing(),robes+" robes");
            assertEquals(robes,binding.zones().size(),"one zone on each robe, no more");
            assertTrue(binding.zones().stream().allMatch(z->z.part()>=2));
        }
        assertEquals(2,HeadProfiles.bind(plain,List.of(leg,body,robe,robe,robe),0).missing());
        // a robe in another place is a rival still: no guess
        assertEquals(2,HeadProfiles.bind(twins,List.of(leg,body,robe,robe,box("root/body",.52)),0).missing());
    }
    private static ModelBox box(String name,double y) { return new ModelBox(name,0,y,0,1,0,0,0,1,0,0,0,1); }
    private static String profile(String type,ModelBox... boxes) {
        var parts=new ArrayList<String>();var zones=new ArrayList<String>();
        for(int i=0;i<boxes.length;i++) {
            parts.add("{\"name\":\""+boxes[i].part()+"\",\"size\":[1,1,1],\"shape\":\"0\",\"center\":[0.5,"+(boxes[i].y()+.5)+",0.5]}");
            if(i>=2) zones.add("{\"part\":"+i+",\"group\":1,\"planes\":[]}");
        }
        return "\""+type+"\":{\"none\":false,\"parts\":["+String.join(",",parts)+"],\"zones\":["+String.join(",",zones)+"]}";
    }
    @Test void theSharedBankIsStillRequired() {
        var files=resources(Map.of("/bank-version.json",bank(mob("a:goat","root/head"))));
        assertThrows(IllegalStateException.class,()->HeadProfiles.loadBank(files,"/bank.json",NO_FILE,true));
    }
    // core's tests run on 26.2's resources: it has no labels of its own, and every zone is the shared file's
    @Test void withoutAVersionsFileNoZoneChanges() throws Exception {
        for(var name:BANKS) {
            assertNull(getClass().getResource(HeadProfiles.versionBank(name)),name);
            JsonObject file;
            try(var in=new InputStreamReader(getClass().getResourceAsStream(name),StandardCharsets.UTF_8)) {
                file=new JsonParser().parse(in).getAsJsonObject().getAsJsonObject("profiles");
            }
            var read=HeadProfiles.loadBank(name,NO_FILE,true);
            assertEquals(file.keySet(),read.keySet(),name);
            int zones=0;
            for(var type:file.keySet()) {
                var profile=read.get(type);var own=file.getAsJsonObject(type);
                assertEquals(own.get("none").getAsBoolean(),profile.none(),type);
                var parts=own.has("parts")?own.getAsJsonArray("parts"):new com.google.gson.JsonArray();
                assertEquals(parts.size(),profile.parts().size(),type);
                for(int i=0;i<parts.size();i++) {
                    var part=parts.get(i).getAsJsonObject();var ref=profile.parts().get(i);
                    assertEquals(part.get("name").getAsString(),ref.name(),type);
                    var size=part.getAsJsonArray("size");var center=part.getAsJsonArray("center");
                    assertArrayEquals(new double[]{size.get(0).getAsDouble(),size.get(1).getAsDouble(),size.get(2).getAsDouble()},ref.size(),type);
                    assertEquals(new Vec3d(center.get(0).getAsDouble(),center.get(1).getAsDouble(),center.get(2).getAsDouble()),ref.center(),type);
                    assertEquals(Long.parseUnsignedLong(part.get("shape").getAsString(),16),ref.shape(),type);
                    assertEquals(part.has("instead")?part.get("instead").getAsInt():-1,ref.instead(),type);
                }
                var marked=own.has("zones")?own.getAsJsonArray("zones"):new com.google.gson.JsonArray();
                assertEquals(marked.size(),profile.zones().size(),type);
                for(int i=0;i<marked.size();i++) {
                    var zone=marked.get(i).getAsJsonObject();var at=profile.zones().get(i);zones++;
                    assertEquals(zone.get("part").getAsInt(),at.part(),type);assertEquals(zone.get("group").getAsInt(),at.group(),type);
                    assertEquals(zone.has("face"),at.face()!=0,type);
                    var planes=zone.getAsJsonArray("planes");assertEquals(planes.size(),at.planes().size(),type);
                    for(int k=0;k<planes.size();k++) {
                        var n=planes.get(k).getAsJsonArray();
                        assertEquals(new HeadZone.Plane(n.get(0).getAsDouble(),n.get(1).getAsDouble(),n.get(2).getAsDouble(),n.get(3).getAsDouble()),at.planes().get(k),type);
                    }
                }
            }
            assertTrue(zones>100,name+" "+zones);
        }
    }
}
