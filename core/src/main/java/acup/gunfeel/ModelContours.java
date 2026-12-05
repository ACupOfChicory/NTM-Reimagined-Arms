package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

// Обводка объединения частей: рёбра, спрятанные внутри соседней детали,
// не являются внешним контуром. Геометрия попаданий от этого не меняется.
public final class ModelContours {
    private ModelContours() {}
    interface Failures {
        void failed(RuntimeException ex);
        Failures FALLBACK=ex -> ModLog.LOGGER.info("[modeldebug] client contour_failed entity=unknown#-1 {}",ex.toString());
    }
    private static final float[] BOX_EDGES=boxEdges();
    // sum и alt — суммы чисел формы (простая и знакопеременная): дешёвый
    // отсев заведомо разных поз до поэлементного сравнения.
    private record Cached(List<ModelBox> shape,List<Vec3d[]> edges,double sum,double alt) {}
    // Прежний кэш на 16 форм: только для замера LEGACY.
    private static final java.util.ArrayDeque<Cached> LEGACY_CACHE=new java.util.ArrayDeque<>();
    // Корзина — формы с одинаковым набором частей и мешей. Числа внутри
    // сверяются с допуском, поэтому в ключ они не входят.
    private static final int BUCKET=128,TOTAL=1024;
    private static final java.util.LinkedHashMap<Long,ArrayList<Cached>> CACHE=new java.util.LinkedHashMap<>(64,.75F,true);
    private static int cachedShapes;
    private static long builds;
    // Анимированный моб меняет позу каждый кадр. Пока новая форма строится
    // в фоне, показывается прежний контур этого моба в текущей системе его
    // тела, но только не старше правила: контур с прошлого кадра (не дольше
    // 0,25 с) или моложе LAG. Старше — кадр ждёт фоновую сборку этого моба
    // (не дольше 0,5 с), а если и она старая, строит контур сразу.
    // born и frame — время и номер вызова outlines, чья поза построена.
    private record Shown(long key,List<Vec3d[]> edges,long born,long frame) {
        Shown(long key,List<Vec3d[]> edges) { this(key,edges,callAt,calls); }
    }
    private static final class Flight {
        final Request request; final List<Object> owners=new ArrayList<>(2);
        final long born=callAt,frame=calls;
        Flight(Request request) { this.request=request; }
    }
    private static final java.util.Map<Object,Shown> SHOWN=new java.util.WeakHashMap<>();
    // Сборки моба в пути: сколько и время и номер вызова новейшей. Следующая
    // начинается, не дожидаясь прежней, если новейшая начата раньше STAGGER
    // (не больше AHEAD сразу): так контур моложе сборки плюс шаг и кадр не ждёт.
    // Без сборки в пути новая поза строится, лишь когда показанный контур старше
    // STAGGER: иначе идущий моб при сотнях кадров в секунду начинал бы сборку
    // каждый кадр (десять идущих ботов держали два ядра), а возраст тот же.
    private static final class Pending { int count; long born,frame; }
    private static final java.util.Map<Object,Pending> WAITING=new java.util.WeakHashMap<>();
    private static final int AHEAD=3;
    // Мобы, чья последняя фоновая сборка упала: им показывается прежний
    // контур, как до правила, а сборка повторяется в фоне.
    private static final java.util.Set<Object> FAILED=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private static final List<Flight> FLIGHTS=new ArrayList<>();
    private static long generation;
    // Часы контура: номер и начало каждого вызова outlines с владельцами
    // (кадра F3+B). По ним же стенд меряет возраст показанного контура.
    private static long calls,callAt;
    // Насколько старым может быть показанный контур, если он не с прошлого
    // кадра: -PcontourLag=<мс>, по умолчанию 1/60 с.
    static final long LAG=(long)(Double.parseDouble(System.getProperty("ntmgunfeel.contourLag","16.667"))*1e6);
    private static final long STAGGER=LAG/3;
    // Сколько вызов outlines может ждать фоновые сборки, на все мобы вместе.
    private static long deadline;
    static synchronized long builds() { return builds; }
    static synchronized long callAt() { return callAt; }
    record Frame(Vec3d origin,Vec3d u,Vec3d v,Vec3d w) {
        Vec3d direction(Vec3d p) { return new Vec3d(p.dot(u),p.dot(v),p.dot(w)); }
        Vec3d local(Vec3d p) { return direction(p.subtract(origin)); }
        Vec3d world(Vec3d p) {
            if(MobBenchMetrics.LEGACY) return origin.add(u.scale(p.x())).add(v.scale(p.y())).add(w.scale(p.z()));
            return new Vec3d(origin.x()+u.x()*p.x()+v.x()*p.y()+w.x()*p.z(),origin.y()+u.y()*p.x()+v.y()*p.y()+w.y()*p.z(),
                    origin.z()+u.z()*p.x()+v.z()*p.y()+w.z()*p.z());
        }
        static Frame of(ModelBox b) {
            Vec3d u=unit(new Vec3d(b.ux(),b.uy(),b.uz()));
            Vec3d v=new Vec3d(b.vx(),b.vy(),b.vz()); v=unit(v.subtract(u.scale(u.dot(v))));
            Vec3d w=u.cross(v);
            if(w.dot(new Vec3d(b.wx(),b.wy(),b.wz()))<0) w=w.scale(-1);
            return new Frame(new Vec3d(b.x(),b.y(),b.z()),u,v,w);
        }
        private static Vec3d unit(Vec3d p) { return p.scale(1/Math.sqrt(p.lengthSqr())); }
        ModelBox local(ModelBox b) {
            Vec3d p=local(new Vec3d(b.x(),b.y(),b.z())),a=direction(new Vec3d(b.ux(),b.uy(),b.uz())),
                    c=direction(new Vec3d(b.vx(),b.vy(),b.vz())),d=direction(new Vec3d(b.wx(),b.wy(),b.wz()));
            return new ModelBox(b.part(),p.x(),p.y(),p.z(),a.x(),a.y(),a.z(),c.x(),c.y(),c.z(),d.x(),d.y(),d.z(),b.mesh());
        }
    }
    record Outline(Frame frame,List<Vec3d[]> edges) {}
    public static synchronized void clear() {
        LEGACY_CACHE.clear(); CACHE.clear(); cachedShapes=0;
        SHOWN.clear(); WAITING.clear(); FAILED.clear(); FLIGHTS.clear(); generation++;
        ModelContours.class.notifyAll();
    }
    public static synchronized List<Vec3d[]> edges(List<ModelBox> boxes) {
        if(boxes.isEmpty()) return List.of();
        var outline=outline(boxes);
        List<Vec3d[]> result=new ArrayList<>(outline.edges().size());
        for(var strip:outline.edges()) {
            Vec3d[] transformed=new Vec3d[strip.length];
            for(int i=0;i<strip.length;i++) transformed[i]=outline.frame().world(strip[i]);
            result.add(transformed);
        }
        return result;
    }
    private record Request(Frame frame,List<ModelBox> shape,long key,double sum,double alt) {}
    static synchronized Outline outline(List<ModelBox> boxes) {
        var request=request(boxes);
        if(MobBenchMetrics.LEGACY) {
            var shape=request.shape();
            Cached cached=null;
            for(var candidate:LEGACY_CACHE) if(same(candidate.shape(),shape)) { cached=candidate; break; }
            if(cached==null) { builds++; cached=new Cached(shape,List.copyOf(collect(shape)),0,0); }
            else LEGACY_CACHE.remove(cached);
            LEGACY_CACHE.addFirst(cached); if(LEGACY_CACHE.size()>16) LEGACY_CACHE.removeLast();
            return new Outline(request.frame(),cached.edges());
        }
        var edges=lookup(request);
        if(edges==null) edges=store(request,List.copyOf(collect(request.shape())));
        return new Outline(request.frame(),edges);
    }
    // Контуры всех мобов кадра. Формы, которых нет в кэше, строятся
    // параллельно: сборка одной формы не зависит от других, результат тот же.
    // owners: владелец каждой формы (сущность) или null, если прежний контур
    // показывать нельзя.
    static synchronized List<Outline> outlines(List<List<ModelBox>> all,List<?> owners) {
        if(MobBenchMetrics.LEGACY) return all.stream().map(ModelContours::outline).toList();
        if(owners!=null) { calls++; callAt=System.nanoTime(); deadline=callAt+500_000_000L; }
        var out=new Outline[all.size()];
        var frames=new Frame[all.size()];
        var refs=new int[all.size()];
        List<Request> pending=new ArrayList<>();
        for(int i=0;i<out.length;i++) {
            var request=request(all.get(i));
            var owner=owners==null?null:owners.get(i);
            refs[i]=-1;
            // Одинаковая поза двух мобов строится один раз, как и прежде,
            // когда второй находил форму, только что добавленную первым.
            for(int p=pending.size()-1;p>=0 && refs[i]<0;p--)
                if(pending.get(p).key()==request.key() && near(pending.get(p).sum(),pending.get(p).alt(),request)
                        && same(pending.get(p).shape(),request.shape())) refs[i]=p;
            if(refs[i]>=0) { frames[i]=request.frame(); continue; }
            var edges=lookup(request);
            if(edges!=null) {
                out[i]=new Outline(request.frame(),edges);
                if(owner!=null) show(owner,new Shown(request.key(),edges));
                continue;
            }
            // Тот же набор частей уже показывался: прежний контур сейчас,
            // новая форма в фоне. Первый показ строится сразу, как раньше.
            var shown=owner==null?null:SHOWN.get(owner);
            if(shown!=null && shown.key()==request.key() && (shown=fresh(shown,owner,request.key()))!=null) {
                out[i]=new Outline(request.frame(),shown.edges());
                var waiting=WAITING.get(owner);
                if(waiting==null?callAt-shown.born()>STAGGER:waiting.count<AHEAD && callAt-waiting.born>STAGGER) later(request,owner);
                continue;
            }
            refs[i]=pending.size(); frames[i]=request.frame(); pending.add(request);
        }
        List<List<Vec3d[]>> built=pending.size()<2?pending.stream().map(r -> List.copyOf(collect(r.shape()))).toList()
                :pending.parallelStream().map(r -> List.copyOf(collect(r.shape()))).toList();
        List<List<Vec3d[]>> stored=new ArrayList<>(built.size());
        for(int p=0;p<pending.size();p++) stored.add(store(pending.get(p),built.get(p)));
        for(int i=0;i<out.length;i++) if(out[i]==null) {
            out[i]=new Outline(frames[i],stored.get(refs[i]));
            var owner=owners==null?null:owners.get(i);
            if(owner!=null) show(owner,new Shown(pending.get(refs[i]).key(),stored.get(refs[i])));
        }
        return List.of(out);
    }
    // Показанный контур, если он годится по правилу; иначе ждёт фоновую сборку
    // этого моба, если в пути есть годная. null — годного нет, строить сразу.
    private static Shown fresh(Shown shown,Object owner,long key) {
        if(FAILED.contains(owner)) return shown;
        for(long now;!good(shown) && WAITING.get(owner) instanceof Pending p && good(p.born,p.frame)
                && deadline-(now=System.nanoTime())>0;) {
            try { ModelContours.class.wait(Math.max(1,Math.min(50,(deadline-now)/1_000_000))); }
            catch(InterruptedException e) { Thread.currentThread().interrupt(); break; }
            var next=SHOWN.get(owner);
            if(next==null || next.key()!=key) return null;
            shown=next;
        }
        return good(shown)?shown:null;
    }
    private static boolean good(Shown s) { return good(s.born(),s.frame()); }
    private static boolean good(long born,long frame) {
        long age=callAt-born;
        return age<=LAG || frame>=calls-1 && age<=250_000_000L;
    }
    // сборка кончилась: снять её с мобов
    private static void landed(Flight flight) {
        FLIGHTS.remove(flight);
        for(var owner:flight.owners) {
            var waiting=WAITING.get(owner);
            if(waiting!=null && --waiting.count<=0) WAITING.remove(owner);
        }
        ModelContours.class.notifyAll();
    }
    // Одна фоновая сборка на позу: моб с той же позой ждёт уже начатую.
    private static void later(Request request,Object owner) {
        Flight flight=null;
        for(var candidate:FLIGHTS)
            if(candidate.request.key()==request.key() && near(candidate.request.sum(),candidate.request.alt(),request)
                    && same(candidate.request.shape(),request.shape())) { flight=candidate; break; }
        if(flight!=null && flight.owners.contains(owner)) return;
        var waiting=WAITING.computeIfAbsent(owner,k -> new Pending());
        if(flight!=null) {
            flight.owners.add(owner); waiting.count++;
            if(flight.born>waiting.born) { waiting.born=flight.born; waiting.frame=flight.frame; }
            return;
        }
        flight=new Flight(request); flight.owners.add(owner); FLIGHTS.add(flight);
        waiting.count++; waiting.born=flight.born; waiting.frame=flight.frame;
        var started=generation; var launched=flight;
        try { java.util.concurrent.ForkJoinPool.commonPool().execute(() -> land(launched,started)); }
        catch(java.util.concurrent.RejectedExecutionException ex) { landed(launched); }
    }
    // поток сборки: построить форму и показать её мобам полёта
    private static void land(Flight flight,long started) {
        var request=flight.request;
        List<Vec3d[]> edges=null;
        try {
            try { edges=List.copyOf(collect(request.shape())); }
            catch(RuntimeException ex) { CoreServices.load(Failures.class,Failures.FALLBACK).failed(ex); }
        } finally {
            // сборка снимается с мобов при любом исходе, и при Error: иначе кадр ждал бы её до срока,
            // а моб с AHEAD такими сборками не начал бы новых
            synchronized(ModelContours.class) {
                if(started!=generation) ModelContours.class.notifyAll();
                else {
                    landed(flight);
                    // упала последняя сборка моба: прежний контур, пока фоновая не выйдет
                    if(edges==null) { for(var owner:flight.owners) if(!WAITING.containsKey(owner)) FAILED.add(owner); }
                    else {
                        var stored=store(request,edges);
                        // сборка, начатая раньше, не затирает более свежий контур
                        for(var owner:flight.owners) {
                            var old=SHOWN.get(owner);
                            if(old==null || old.born()<=flight.born) show(owner,new Shown(request.key(),stored,flight.born,flight.frame));
                        }
                    }
                }
            }
        }
    }
    private static void show(Object owner,Shown shown) { SHOWN.put(owner,shown); FAILED.remove(owner); }
    private static Request request(List<ModelBox> boxes) {
        // Общее перемещение и поворот не меняют топологию контура. Храним
        // его в ортонормированной системе первой детали, без масштаба:
        // изменение размеров или относительной позы всё ещё меняет ключ.
        var frame=Frame.of(boxes.getFirst());
        var local=new ModelBox[boxes.size()];
        for(int i=0;i<local.length;i++) local[i]=frame.local(boxes.get(i));
        var shape=List.of(local);
        long key=shape.size();
        for(var box:shape) key=(key*31+box.part().hashCode())*31+Long.hashCode(box.mesh());
        double sum=0,alt=0;
        for(var box:shape) {
            sum+=box.x()+box.y()+box.z()+box.ux()+box.uy()+box.uz()+box.vx()+box.vy()+box.vz()+box.wx()+box.wy()+box.wz();
            alt+=box.x()-box.y()+box.z()-box.ux()+box.uy()-box.uz()+box.vx()-box.vy()+box.vz()-box.wx()+box.wy()-box.wz();
        }
        return new Request(frame,shape,key,sum,alt);
    }
    // Попадание возвращает тот же список рёбер: по нему же GPU-кэш
    // ModelDebugLines находит готовый буфер.
    private static List<Vec3d[]> lookup(Request request) {
        var bucket=CACHE.get(request.key());
        if(bucket==null) return null;
        for(int i=0;i<bucket.size();i++) {
            var candidate=bucket.get(i);
            if(!near(candidate.sum(),candidate.alt(),request) || !same(candidate.shape(),request.shape())) continue;
            if(i>0) { bucket.remove(i); bucket.addFirst(candidate); }
            return candidate.edges();
        }
        return null;
    }
    private static List<Vec3d[]> store(Request request,List<Vec3d[]> edges) {
        builds++;
        var bucket=CACHE.computeIfAbsent(request.key(),k -> new ArrayList<>());
        bucket.addFirst(new Cached(request.shape(),edges,request.sum(),request.alt())); cachedShapes++;
        if(bucket.size()>BUCKET) { bucket.removeLast(); cachedShapes--; }
        // Сначала уходят формы из давно не встречавшихся корзин.
        var iterator=CACHE.values().iterator();
        while(cachedShapes>TOTAL && iterator.hasNext()) {
            var eldest=iterator.next();
            if(eldest==bucket) continue;
            cachedShapes-=eldest.size(); iterator.remove();
        }
        return edges;
    }
    private static final double TOLERANCE=1./32768;
    // Необходимое условие same(): каждое из 12·n чисел отличается не больше
    // допуска, значит, и суммы — не больше 12·n·допуск (плюс округление).
    // Ответ same() не меняется, отсеиваются лишь заведомо разные позы.
    private static boolean near(double sum,double alt,Request request) {
        if(MobBenchMetrics.LEGACY) return true;
        double bound=12*request.shape().size()*TOLERANCE+1e-9;
        // Через отрицание, как в same(): NaN там не отсекает, не отсекает и здесь.
        return !(Math.abs(sum-request.sum())>bound) && !(Math.abs(alt-request.alt())>bound);
    }
    private static boolean same(List<ModelBox> a,List<ModelBox> b) {
        if(a.size()!=b.size()) return false;
        // Матрицы GPU содержат float: обратный поворот даёт шум в несколько
        // миллионных блока. Допуск меньше допуска объединения поверхностей.
        final double tolerance=TOLERANCE;
        if(MobBenchMetrics.LEGACY) {
            for(int i=0;i<a.size();i++) {
                var x=a.get(i); var y=b.get(i);
                if(x.mesh()!=y.mesh() || !x.part().equals(y.part())) return false;
                double[] p=x.numbers(),q=y.numbers();
                for(int n=0;n<p.length;n++) if(Math.abs(p[n]-q[n])>tolerance) return false;
            }
            return true;
        }
        // Сначала дешёвые числа и меши, имена частей — только у совпавшей формы.
        for(int i=0;i<a.size();i++) {
            var x=a.get(i); var y=b.get(i);
            if(x.mesh()!=y.mesh()) return false;
            if(Math.abs(x.x()-y.x())>tolerance || Math.abs(x.y()-y.y())>tolerance || Math.abs(x.z()-y.z())>tolerance
                    || Math.abs(x.ux()-y.ux())>tolerance || Math.abs(x.uy()-y.uy())>tolerance || Math.abs(x.uz()-y.uz())>tolerance
                    || Math.abs(x.vx()-y.vx())>tolerance || Math.abs(x.vy()-y.vy())>tolerance || Math.abs(x.vz()-y.vz())>tolerance
                    || Math.abs(x.wx()-y.wx())>tolerance || Math.abs(x.wy()-y.wy())>tolerance || Math.abs(x.wz()-y.wz())>tolerance) return false;
        }
        for(int i=0;i<a.size();i++) if(!a.get(i).part().equals(b.get(i).part())) return false;
        return true;
    }
    // The parts of a mob for F3+B: the pieces of NTM's own models (its suits, its OBJ models: ModelMesh.grouped) by
    // group, the rest (cubes, Flywheel's meshes) together as before. The pieces of one group lie in one box, one after
    // another, and the group is outlined on its own in its own box, the same outline whatever the pose, so it is built
    // once and only its matrix moves. What a group loses is what lay between it and the rest: a seam where it lies
    // flush on another part is not taken out. The rest goes to collect whole, which leaves out an inner layer itself (so
    // the list, the key its background builds go by, is the same whatever the pose); a group inside any other part is
    // left out here. A part of the rest inside a group stays (collect does not see the group): the mask hides it.
    record Split(List<ModelBox> together,List<List<ModelBox>> groups) {}
    static Split split(List<ModelBox> boxes) {
        List<ModelBox> together=new ArrayList<>(boxes.size());
        List<List<ModelBox>> groups=new ArrayList<>();
        int[][] parents=null;
        ModelBox last=null;
        for(int b=0;b<boxes.size();b++) {
            var box=boxes.get(b);
            if(box.mesh()==0 || !ModelMesh.grouped(box.mesh())) { together.add(box); continue; }
            if(parents==null) parents=parents(boxes);
            boolean nested=false;
            for(int i:parents[b]) if(boxes.get(i).encloses(box)) { nested=true; break; }
            if(nested) continue;
            if(last!=null && sameBox(last,box)) groups.getLast().add(box);
            else { var group=new ArrayList<ModelBox>(2); group.add(box); groups.add(group); }
            last=box;
        }
        return new Split(together,groups);
    }
    // the parts each part could lie inside (its name under theirs, as collect asks it), by the mob's names: a mob's
    // parts are the same from frame to frame, and it is only whether one lies in the other that the pose changes
    private static final java.util.LinkedHashMap<List<String>,int[][]> PARENTS=new java.util.LinkedHashMap<>(64,.75F,true);
    private static synchronized int[][] parents(List<ModelBox> boxes) {
        var names=new String[boxes.size()];
        for(int i=0;i<names.length;i++) names[i]=boxes.get(i).part();
        var key=List.of(names);
        var cached=PARENTS.get(key);
        if(cached!=null) return cached;
        var out=new int[names.length][];
        for(int b=0;b<names.length;b++) {
            int[] found=new int[0];
            for(int i=0;i<names.length;i++)
                if(i!=b && names[b].length()>names[i].length() && names[b].startsWith(names[i]) && names[b].charAt(names[i].length())=='/') {
                    found=java.util.Arrays.copyOf(found,found.length+1); found[found.length-1]=i;
                }
            out[b]=found;
        }
        PARENTS.put(key,out);
        if(PARENTS.size()>256) PARENTS.remove(PARENTS.keySet().iterator().next());
        return out;
    }
    private static boolean sameBox(ModelBox a,ModelBox b) {
        return a.x()==b.x() && a.y()==b.y() && a.z()==b.z() && a.ux()==b.ux() && a.uy()==b.uy() && a.uz()==b.uz()
                && a.vx()==b.vx() && a.vy()==b.vy() && a.vz()==b.vz() && a.wx()==b.wx() && a.wy()==b.wy() && a.wz()==b.wz()
                && a.part().equals(b.part());
    }
    private static List<Vec3d[]> collect(List<ModelBox> boxes) {
        List<Vec3d[]> out=new ArrayList<>();
        var surface=new ContourSurface(boxes);
        var prefixes=new String[boxes.size()];
        for(int i=0;i<prefixes.length;i++) prefixes[i]=boxes.get(i).part()+"/";
        for(var box:boxes) {
            // Вложенная внутренняя деталь (например, внутренний слой головы)
            // не добавляет второй каркас под внешней частью того же узла.
            boolean nested=false;
            for(int i=0;i<prefixes.length && !nested;i++) {
                var parent=boxes.get(i);
                nested=parent!=box && box.part().startsWith(prefixes[i]) && parent.encloses(box);
            }
            if(nested) continue;
            float[] edges=box.mesh()==0?BOX_EDGES:ModelMesh.get(box.mesh()).edges();
            List<Vec3d> visible=new ArrayList<>();
            for(int i=0;i<edges.length;i+=6) {
                Vec3d a=point(box,edges[i],edges[i+1],edges[i+2]),b=point(box,edges[i+3],edges[i+4],edges[i+5]);
                List<double[]> intervals=new ArrayList<>(); intervals.add(new double[]{0,1});
                for(int o=0;o<boxes.size();o++) {
                    var other=boxes.get(o);
                    if(other==box || other.mesh()!=0) continue;
                    var hidden=surface.interiorSpan(o,a,b);
                    if(hidden==null) continue;
                    List<double[]> next=new ArrayList<>();
                    for(var span:intervals) {
                        if(hidden[1]<=span[0] || hidden[0]>=span[1]) next.add(span);
                        else {
                            if(hidden[0]>span[0]) next.add(new double[]{span[0],hidden[0]});
                            if(hidden[1]<span[1]) next.add(new double[]{hidden[1],span[1]});
                        }
                    }
                    intervals=next;
                    if(intervals.isEmpty()) break;
                }
                surface.append(visible,a,b,intervals,box);
            }
            if(!visible.isEmpty()) out.add(visible.toArray(Vec3d[]::new));
        }
        return out;
    }
    static Vec3d point(ModelBox b,double x,double y,double z) {
        return new Vec3d(b.x()+x*b.ux()+y*b.vx()+z*b.wx(),b.y()+x*b.uy()+y*b.vy()+z*b.wy(),b.z()+x*b.uz()+y*b.vz()+z*b.wz());
    }
    private static float[] boxEdges() {
        float[] out=new float[72]; int at=0;
        for(int i=0;i<8;i++) for(int bit=1;bit<=4;bit<<=1) if((i&bit)==0) for(int p:new int[]{i,i|bit}) {
            out[at++]=(p&1)==0?0:1; out[at++]=(p&2)==0?0:1; out[at++]=(p&4)==0?0:1;
        }
        return out;
    }
}
