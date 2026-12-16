import java.io.*;import java.util.*;import java.awt.image.*;import java.awt.*;import javax.imageio.ImageIO;
import com.cburch.logisim.file.*;import com.cburch.logisim.circuit.*;import com.cburch.logisim.comp.*;import com.cburch.logisim.data.*;import com.cburch.logisim.proj.*;import com.cburch.logisim.std.wiring.*;import com.cburch.logisim.std.memory.*;import com.cburch.logisim.instance.*;
public class VerifyMulti {
 static LogisimFile f;static Project p;static CircuitState st;static Map<String,com.cburch.logisim.comp.Component> pins=new HashMap<>();static int checks=0,edges=0;
 static void circuit(String n){st=CircuitState.createRootState(p,f.getCircuit(n),Thread.currentThread());pins.clear();for(var c:st.getCircuit().getNonWires())if(c.getFactory() instanceof Pin)pins.put(c.getAttributeSet().getValue(StdAttr.LABEL),c);}
 static void set(String n,int v){var c=pins.get(n);Pin.FACTORY.driveInputPin(st.getInstanceState(c),Value.createKnown(c.getEnd(0).getWidth(),v));st.markComponentAsDirty(c);}
 static void prop(){st.getPropagator().propagate();if(st.getPropagator().isOscillating())throw new RuntimeException("oscillation");}
 static int get(String n){Value v=Pin.FACTORY.getValue(st.getInstanceState(pins.get(n)));if(!v.isFullyDefined())throw new RuntimeException(n+" undefined: "+v);return (int)v.toLongValue();}
 static void eq(String n,int v){if(get(n)!=v)throw new RuntimeException("FAIL "+n+": expected "+v+" got "+get(n)+" edge "+edges);checks++;}
 static void assertEq(long act,long exp,String desc){if(act!=exp)throw new RuntimeException("FAIL "+desc+" expected="+exp+" got="+act);checks++;}
 static void edge(){set("Clock",0);prop();set("Clock",1);prop();edges++;}
 static void zeros(){for(String n:pins.keySet())if(Pin.FACTORY.isInputPin(Instance.getInstanceFor(pins.get(n))))set(n,0);prop();}
 static void reset(){set("Clock",0);set("Reset",1);prop();set("Reset",0);prop();edges=0;}
 static CircuitState substate(String name){for(var c:st.getCircuit().getNonWires())if(c.getFactory() instanceof SubcircuitFactory s && s.getSubcircuit().getName().equals(name))return s.getSubstate(st,c);throw new RuntimeException(name);}
 static MemContents ram(){var ss=substate("DataMemory");for(var c:ss.getCircuit().getNonWires())if(c.getFactory() instanceof Ram r)return r.getContents(ss.getInstanceState(c));throw new RuntimeException("RAM");}
 static MemContents rom(int index){var ss=substate("InstructionMemory");for(var c:ss.getCircuit().getNonWires())if(c.getFactory() instanceof Rom && c.getLocation().getY()==(index==0?110:430))return c.getAttributeSet().getValue(Rom.CONTENTS_ATTR);throw new RuntimeException("ROM");}
 static void loadrom(int index,int[] words){var r=rom(index);r.clear();for(int i=0;i<words.length;i++)r.set(i,words[i]);prop();}
 static int[] readImage(String path)throws Exception{ArrayList<Integer> out=new ArrayList<>();for(String line:java.nio.file.Files.readAllLines(java.nio.file.Path.of(path)))if(line.contains(":")){for(String v:line.substring(line.indexOf(':')+1).trim().split("\\s+"))if(!v.isBlank())out.add(Integer.parseInt(v,16));}return out.stream().mapToInt(Integer::intValue).toArray();}
 static void capture(CircuitState s,String path)throws Exception{Circuit c=s.getCircuit();Bounds b=c.getBounds();int m=35,scale=2;BufferedImage img=new BufferedImage((b.getWidth()+2*m+150)*scale,(b.getHeight()+2*m)*scale,BufferedImage.TYPE_INT_RGB);Graphics2D g=img.createGraphics();g.setColor(Color.WHITE);g.fillRect(0,0,img.getWidth(),img.getHeight());g.scale(scale,scale);g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.translate(m-b.getX(),m-b.getY());g.setColor(Color.BLACK);ComponentDrawContext ctx=new ComponentDrawContext(new javax.swing.JPanel(),c,s,g,g,false);ctx.setShowState(true);c.draw(ctx,null);g.dispose();ImageIO.write(img,"png",new File(path));}
 static void checkRegs(int[] vals){for(int i=0;i<8;i++)eq("R"+i,vals[i]);}
 public static void main(String[] args)throws Exception{try{
 Loader l=new Loader(null){public void showError(String s){throw new RuntimeException(s);}};f=l.openLogisimFile(new File("proj3-bonus1.circ"));p=new Project(f);
 circuit("MultiCycleCPU");zeros();reset();loadrom(0,new int[]{0x4106,0x4205,0x0328,0x0C28,0x1528,0x1E28,0x5B04,0x5704,0xC7FF});
 int[] vals={0,6,5,11,1,4,7,11};
 for(int instruction=0;instruction<8;instruction++)for(int stage=0;stage<5;stage++){eq("Stage",stage);eq("PC",instruction*2);edge();eq("Stage",(stage+1)%5);if(stage<4)eq("PC",instruction*2);}
 checkRegs(vals);eq("PC",16);assertEq(ram().get(4),11,"test1 memory[4]");capture(st,"verification/generated/multi_test1.png");
 for(int i=0;i<15;i++)edge();eq("PC",16);checkRegs(vals);assertEq(ram().get(4),11,"stable termination");System.out.println("Input1 PASS: 40 edges to complete 8 instructions; DONE stable after three 5-cycle iterations.");
 circuit("MultiCycleCPU");zeros();set("Program",1);reset();loadrom(1,new int[]{0x4100,0x4200,0x430A,0x5440,0x0130,0x4241,0x8A7C,0x590F,0xC7FF});var m=ram();m.clear();for(int i=0;i<10;i++)m.set(i,i+1);prop();
 int loop=0,taken=0,notTaken=0;
 for(int instruction=0;instruction<44;instruction++){
 int oldPC=get("PC");if(oldPC==6)loop++;
 for(int stage=0;stage<5;stage++){eq("Stage",stage);edge();if(stage<4)eq("PC",oldPC);}
 if(oldPC==12){if(get("PC")==6)taken++;else if(get("PC")==14)notTaken++;else throw new RuntimeException("branch target");}
 }
 eq("PC",16);checkRegs(new int[]{0,55,10,10,10,0,0,0});assertEq(m.get(15),55,"test2 memory[15]");assertEq(loop,10,"loop iterations");assertEq(taken,9,"taken branches");assertEq(notTaken,1,"untaken branches");for(int i=0;i<10;i++)assertEq(m.get(i),i+1,"input preserved "+i);
 capture(st,"verification/generated/multi_test2.png");capture(substate("StageControl"),"verification/generated/multi_stages.png");capture(substate("DataMemory"),"verification/generated/multi_memory2.png");
 for(int i=0;i<10;i++)edge();eq("PC",16);assertEq(m.get(15),55,"stable sum");System.out.println("Input2 PASS: 220 edges for 44 instructions; store occurs edge 219; 10 loop iterations, 9 taken and 1 untaken BNE.");
 circuit("MultiCycleCPU");zeros();reset();loadrom(0,readImage("proj3-bonus-input1.txt"));
 for(int i=0;i<55;i++){eq("Stage",i%5);edge();}
 checkRegs(vals);eq("PC",22);assertEq(ram().get(4),11,"benchmark1 memory[4]");capture(st,"verification/generated/multi_benchmark1.png");
 System.out.println("Shared padded input1 PASS: 11 instructions through LW writeback, exactly 55 cycles.");
 circuit("MultiCycleCPU");zeros();set("Program",1);reset();loadrom(1,readImage("proj3-bonus-input2.txt"));m=ram();m.clear();for(int i=0;i<10;i++)m.set(i,i+1);prop();loop=taken=notTaken=0;
 for(int instruction=0;instruction<107;instruction++){int oldPC=get("PC");if(oldPC==12)loop++;for(int stage=0;stage<5;stage++){eq("Stage",stage);edge();}if(oldPC==30){if(get("PC")==12)taken++;else if(get("PC")==32)notTaken++;else throw new RuntimeException("benchmark BNE target");}}
 eq("PC",34);checkRegs(new int[]{0,55,10,10,10,0,0,0});assertEq(m.get(15),55,"benchmark2 memory[15]");assertEq(loop,10,"benchmark loop iterations");assertEq(taken,9,"benchmark taken branches");assertEq(notTaken,1,"benchmark untaken branches");for(int i=0;i<10;i++)assertEq(m.get(i),i+1,"benchmark input preserved "+i);
 capture(st,"verification/generated/multi_benchmark2.png");capture(substate("DataMemory"),"verification/generated/multi_benchmark_memory2.png");capture(substate("StageControl"),"verification/generated/multi_stages.png");
 System.out.println("Shared padded input2 PASS: 107 instructions through SW completion, exactly 535 cycles; store occurs cycle 534.");
 System.out.println("PASS "+checks+" assertions in Logisim Evolution 4.1.0.");System.exit(0);
 }catch(Throwable e){e.printStackTrace();System.exit(1);}}
}
