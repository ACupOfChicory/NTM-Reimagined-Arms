package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

class ArmEditorPanelSameTest {
    static final ToIntFunction<String> WIDTH = s -> {
        int w=0;
        for (int i=0;i<s.length();i++) w+=s.charAt(i)==' '?4:s.charAt(i)<128?6:7;
        return w;
    };

    record Button(String label,String hint,boolean active,int x,int y,int w,int h) {}
    record Slider(String text,String hint,int x,int y,int w,int h) {}
    record Text(String text,String hint,int x,int y,int w) {}
    static final class Widgets implements ArmEditorPanel.Widgets {
        final Map<String,Button> buttons=new LinkedHashMap<>();
        final List<Slider> sliders=new ArrayList<>();
        final List<Text> texts=new ArrayList<>();
        List<Integer> lane;
        public void button(ArmEditor.Action a,int x,int y,int w,int h) {
            buttons.put(a.id(),new Button(a.label(),a.hint(),a.active(),x,y,w,h));
            assertEquals(ArmEditorPanelOld.buttonTip(a),ArmEditorPanel.buttonTip(a));
        }
        public void slider(ArmEditor.Setting s,int x,int y,int w,int h,String hint) {
            sliders.add(new Slider(s.text(),hint,x,y,w,h));
            assertEquals(Double.doubleToLongBits(ArmEditorPanelOld.initial(s)),
                    Double.doubleToLongBits(ArmEditorPanel.initial(s)));
            assertEquals(ArmEditorPanelOld.sliderTip(s,hint),ArmEditorPanel.sliderTip(s,hint));
            assertEquals(ArmEditorPanelOld.typingTip(s),ArmEditorPanel.typingTip(s));
            for(double value:new double[]{0,.125,.5,1,Double.NaN}) {
                float target=ArmEditorPanelOld.target(s,value);
                ArmRestSameTest.bits(target,ArmEditorPanel.target(s,value));
                assertEquals(ArmEditorPanelOld.sliderText(s,value),ArmEditorPanel.sliderText(s,value));
            }
        }
        public void text(String s,String hint,int x,int y,int w) { texts.add(new Text(s,hint,x,y,w)); }
        public void lane(int x,int y,int w,int h) { lane=List.of(x,y,w,h); }
    }

    static void compare(ArmEditor e,int width,int height,Map<String,int[]> moves,boolean lane) {
        int room=e.room;
        Widgets a=new Widgets(), b=new Widgets();
        ArmEditorPanel now=new ArmEditorPanel(e,WIDTH);
        now.layout(width,height,moves,a);
        int newRoom=e.room;
        e.room=room;
        ArmEditorPanelOld old=new ArmEditorPanelOld(e,WIDTH,width,height,moves,b);
        old.init();
        assertEquals(newRoom,e.room);
        assertEquals(b.buttons,a.buttons); assertEquals(b.sliders,a.sliders); assertEquals(b.texts,a.texts); assertEquals(b.lane,a.lane);
        assertEquals(old.panelW,now.panelW); assertEquals(old.need,now.need);
        assertEquals(old.timelineY,now.timelineY); assertEquals(old.timelineH,now.timelineH); assertEquals(old.textY,now.textY);
        assertEquals(old.actionsShown,now.actionsShown); assertEquals(old.signature(),now.signature());
        assertEquals(old.title(),now.title()); assertEquals(old.now(),now.now());
        assertEquals(old.where(),now.where()); assertEquals(old.baseGun(),now.baseGun());
        if(lane) {
            int x=90,y=now.timelineY,w=now.panelW-86,h=now.timelineH;
            var before=old.new Lane(x,y,w,h);
            List<List<Integer>> aa=new ArrayList<>(),bb=new ArrayList<>();
            List<String> ah=new ArrayList<>(),bh=new ArrayList<>();
            now.lane(x,y,w,h,x+2,y+16+ArmEditor.Track.values().length*10+2,moves,
                    (x0,y0,x1,y1,c)->aa.add(List.of(x0,y0,x1,y1,c)),ah::add);
            before.extractWidgetRenderState(new ArmEditorPanelOld.GuiGraphicsExtractor(
                    (x0,y0,x1,y1,c)->bb.add(List.of(x0,y0,x1,y1,c)),bh::add),
                    x+2,y+16+ArmEditor.Track.values().length*10+2,0);
            assertEquals(bb,aa); assertEquals(bh,ah);
            for(double mx:new double[]{x-1,x,x+.5,x+w,x+w+1,Double.NaN})
                ArmRestSameTest.bits(before.timeAt(mx),now.timeAt(mx,x,w));
            for(float t:new float[]{-1,0,.5F,e.duration(),Float.NaN})
                assertEquals(before.xAt(t),now.xAt(t,x,w));
        }
    }

    @Test
    void layoutTextsAndLanesAcrossModelStates() throws Exception {
        var opened=Grips.snapshot();
        var files=ArmFiles.dir;
        ArmFiles.dir=java.nio.file.Files.createTempDirectory("arm-panel");
        try {
            Map<String,Set<String>> guns=new TreeMap<>(ArmClips.jarGuns());
            guns.put("gunfeel:no_animations",Set.of());
            int states=0,turn=0;
            for(var gun:guns.entrySet()) {
                ArmEditor e=new ArmEditor(gun.getKey(),ArmClips.clips(gun.getValue(),"",true,true));
                for(var page:ArmEditor.Page.values()) for(int hand=0;hand<2;hand++)
                    for(var track:ArmEditor.Track.values()) {
                        e.page=page; e.hand=hand; e.track=track;
                        for(int clip=0;clip<Math.max(1,e.clipList().size());clip++) {
                            e.clip=clip;
                            // the start, the middle, the end and at most three of the track's keys, spread over it;
                            // playing only in the middle
                            float middle=e.duration()/2F;
                            var times=new TreeSet<Float>(List.of(0F,middle,(float)e.duration()));
                            var keys=new ArrayList<Float>(new TreeSet<Float>(e.keys(track)));
                            for(int k=0;k<Math.min(3,keys.size());k++)
                                times.add(keys.get(keys.size()<=3?k:k*(keys.size()-1)/2));
                            // the pages without a timeline or keys: one of the times, each in its turn
                            if(page!=ArmEditor.Page.KEY&&page!=ArmEditor.Page.TIME)
                                times=new TreeSet<>(List.of(new ArrayList<>(times).get(turn++%times.size())));
                            for(float time:times) for(boolean playing:time==middle?new boolean[]{false,true}:new boolean[]{false})
                                for(var view:page==ArmEditor.Page.KEY?ArmEditor.KeyView.values():new ArmEditor.KeyView[]{ArmEditor.KeyView.WHERE}) {
                                e.time=time; e.playing=playing;
                                e.keyView=view;
                                int[][] sizes={{640,240},{1280,720},{2560,1440}};
                                int[] size=sizes[states%3];
                                compare(e,size[0],size[1],ArmClips.MOVES,page==ArmEditor.Page.TIME);
                                states++;
                            }
                        }
                    }
            }
            assertTrue(states>10000,"states "+states);
        } finally { Grips.restoreUnsaved(opened); Config.select(null); ArmFiles.dir=files; }
    }

    @Test
    void animationSamplingMatchesTheOriginal() {
        for(int key=-1;key<=400;key++) for(int modifiers=0;modifiers<16;modifiers++)
            assertEquals(ArmEditorPanelOld.key(key,modifiers),ArmEditorPanel.key(key,modifiers));
        ArmEditorPanelOld.parts=List.of("part","still","absent");
        Random r=new Random(421);
        for(int n=0;n<150;n++) {
            int duration=n*13;
            double[][] samples=new double[duration/ArmEditor.STEP+2][];
            for(int i=0;i<samples.length;i++) samples[i]=new double[]{r.nextInt(4),i%13==0?Double.NaN:0};
            ArmEditorPanel.Animation a=new ArmEditorPanel.Animation() {
                public int duration(){return duration;}
                public ArmEditorPanel.Bus bus(String name){
                    if(name.equals("part")) return ms->samples[ms/ArmEditor.STEP];
                    if(name.equals("still")) return ms->new double[]{0,0};
                    return null;
                }
            };
            ArmEditorPanel.Animation b=new ArmEditorPanel.Animation() {
                public int duration(){return duration;}
                public ArmEditorPanel.Bus bus(String name){return name.equals("part")?ms->new double[]{1,0}:a.bus(name);}
            };
            var ao=new ArmEditorPanelOld.BusAnimation(a); var bo=new ArmEditorPanelOld.BusAnimation(b);
            assertEquals(ArmEditorPanelOld.same(ao,bo),ArmEditorPanel.same(a,b,ArmEditorPanelOld.parts));
            ArmEditor e=new ArmEditor("gunfeel:empty",ArmClips.clips(Set.of()));
            var old=new ArmEditorPanelOld(e,WIDTH,800,600,Map.of(),new Widgets());
            old.animations.put("clip",ao);
            Map<String,int[]> x=old.moves("clip"), y=ArmEditorPanel.moves(a,ArmEditorPanelOld.parts);
            assertEquals(x.keySet(),y.keySet());
            for(String bus:x.keySet()) assertArrayEquals(x.get(bus),y.get(bus));
        }
    }
}
