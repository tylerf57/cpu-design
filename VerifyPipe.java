import java.io.*;import java.util.*;import java.awt.image.*;import java.awt.*;import javax.imageio.ImageIO;
import com.cburch.logisim.file.*;import com.cburch.logisim.circuit.*;import com.cburch.logisim.comp.*;import com.cburch.logisim.data.*;import com.cburch.logisim.proj.*;import com.cburch.logisim.std.wiring.*;import com.cburch.logisim.instance.*;import com.cburch.logisim.std.memory.*;
public class VerifyPipe {
 static LogisimFile f;static Project p;static CircuitState st;static Map<String,com.cburch.logisim.comp.Component> pins=new HashMap<>();static int checks=0,cycles=0;
 static void circuit(String n){st=CircuitState.createRootState(p,f.getCircuit(n),Thread.currentThread());pins.clear();for(var c:st.getCircuit().getNonWires())if(c.getFactory() instanceof Pin)pins.put(c.getAttributeSet().getValue(StdAttr.LABEL),c);}
 static void set(String n,int v){var c=pins.get(n);Pin.FACTORY.driveInputPin(st.getInstanceState(c),Value.createKnown(c.getEnd(0).getWidth(),v));st.markComponentAsDirty(c);}
 static void prop(){st.getPropagator().propagate();if(st.getPropagator().isOscillating())throw new RuntimeException("oscillation");}
 static int get(String n){Value v=Pin.FACTORY.getValue(st.getInstanceState(pins.get(n)));if(!v.isFullyDefined())throw new RuntimeException(n+" undefined: "+v);return (int)v.toLongValue();}
 static void eq(String n,int v){if(get(n)!=v)throw new RuntimeException("FAIL "+n+": expected "+v+" got "+get(n)+" at cycle "+cycles);checks++;}
 static void ck(boolean b,String msg){if(!b)throw new RuntimeException(msg+" at cycle "+cycles);checks++;}
 static void capture(String path)throws Exception{Circuit c=st.getCircuit();Bounds b=c.getBounds();captureArea(path,b.getX()-30,b.getY()-30,b.getWidth()+130,b.getHeight()+60);}
 static void captureArea(String path,int x,int y,int w,int h)throws Exception{Circuit c=st.getCircuit();int scale=2;BufferedImage img=new BufferedImage(w*scale,h*scale,BufferedImage.TYPE_INT_RGB);Graphics2D g=img.createGraphics();g.setColor(Color.WHITE);g.fillRect(0,0,img.getWidth(),img.getHeight());g.scale(scale,scale);g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.translate(-x,-y);g.setColor(Color.BLACK);ComponentDrawContext ctx=new ComponentDrawContext(new javax.swing.JPanel(),c,st,g,g,false);ctx.setShowState(true);c.draw(ctx,null);g.dispose();ImageIO.write(img,"png",new File(path));}
 static void edge(){set("Clock",0);prop();set("Clock",1);prop();cycles++;}
 static void reset(int program){circuit("PipelinedCPU");set("Clock",0);set("Program",program);set("Reset",1);prop();set("Reset",0);prop();cycles=0;}
 static CircuitState substate(CircuitState state,String name){for(var c:state.getCircuit().getNonWires())if(c.getFactory() instanceof SubcircuitFactory sf&&sf.getSubcircuit().getName().equals(name))return sf.getSubstate(state,c);throw new RuntimeException("missing sub "+name);}
 static MemContents ram(){CircuitState cs=substate(st,"DataMemory");for(var c:cs.getCircuit().getNonWires())if(c.getFactory() instanceof Ram r)return r.getContents(cs.getInstanceState(c));throw new RuntimeException("missing RAM");}
 static void capSub(String name,String filename)throws Exception{CircuitState saved=st;st=substate(st,name);capture(filename);st=saved;}
 public static void main(String[] args)throws Exception{try{Loader l=new Loader(null){public void showError(String s){throw new RuntimeException(s);}};f=l.openLogisimFile(new File("proj3-bonus2.circ"));p=new Project(f);
 reset(0);ram().clear();prop();int retired=0;
 for(int i=1;i<=15;i++){
  if(get("WB_Valid")==1)retired++;
  System.out.printf("BEFORE %d PC=%04X ID=%04X EX=%04X MEM=%04X WB=%04X RW=%d C=%04X%n",i,get("PC"),get("ID_PC"),get("EX_PC"),get("MEM_PC"),get("WB_PC"),get("WB_Write"),get("WB_Control"));
  edge();
 }
 int[] expected={0,6,5,11,1,4,7,11};for(int i=0;i<8;i++)eq("R"+i,expected[i]);ck(ram().get(4)==11,"test1 RAM4");ck(retired==11,"test1 retired instruction count");
 System.out.println("TEST1 PASS: 15 cycles; 11 retired instructions including 3 NOPs; R7=000B; Mem[4]=000B.");
 capture("verification/generated/pipe_test1_overall.png");captureArea("verification/generated/pipe_test1_registers.png",30,2730,2900,170);capSub("DataMemory","verification/generated/pipe_test1_ram.png");capSub("InstructionMemory","verification/generated/pipe_instruction_memory.png");
 for(int i=0;i<12;i++)edge();for(int i=0;i<8;i++)eq("R"+i,expected[i]);ck(ram().get(4)==11,"stable DONE test1");
 reset(1);ram().clear();for(int i=0;i<10;i++)ram().set(i,i+1);prop();int taken=0,notTaken=0,loads=0,ret=0,storeCycle=0,storeRetire=0,stores=0;
 for(int i=1;i<=180;i++){
  if(get("EX_Valid")==1&&get("EX_PC")==12)loads++;
  if(get("EX_Valid")==1&&get("EX_PC")==30){if(get("EX_TakeBranch")==1)taken++;else notTaken++;}
  boolean flushing=get("Redirect")==1;
  if(get("MEM_Write")==1)stores++;
  if(get("MEM_Valid")==0)eq("MEM_Write",0);if(get("WB_Valid")==0)eq("WB_Write",0);
  if(get("WB_Valid")==1){ret++;if(get("WB_PC")==32&&storeRetire==0)storeRetire=i;}
  edge();
  if(flushing){eq("ID_Valid",0);eq("EX_Valid",0);eq("EX_Control",0);}
  if(storeCycle==0&&ram().get(15)==55)storeCycle=i;
  if(storeRetire>0)break;
 }
 eq("R1",55);eq("R2",10);eq("R3",10);eq("R4",10);eq("R0",0);ck(ram().get(15)==55,"test2 RAM15");for(int i=0;i<10;i++)ck(ram().get(i)==i+1,"test2 source memory "+i);ck(taken==9,"BNE taken count");ck(notTaken==1,"BNE fallthrough count");ck(loads==10,"loop iterations");ck(ret==107,"retired instructions through SW");ck(stores==1,"wrong-path stores must be suppressed");
 System.out.printf("TEST2 PASS: store edge=%d; SW retired edge=%d; %d retired; 10 loop iterations; 9 taken 1 not taken; Mem[15]=0037.%n",storeCycle,storeRetire,ret);
 capture("verification/generated/pipe_test2_overall.png");captureArea("verification/generated/pipe_fetch_decode.png",30,45,3030,1200);captureArea("verification/generated/pipe_execute_memory_writeback.png",30,1290,3030,1400);captureArea("verification/generated/pipe_test2_registers.png",30,2730,2900,170);capSub("DataMemory","verification/generated/pipe_test2_ram.png");capSub("RegisterFile","verification/generated/pipe_register_file.png");
 for(String name:new String[]{"IF_ID","ID_EX","EX_MEM","MEM_WB"})capSub(name,"verification/generated/pipe_"+name+".png");
 for(int i=0;i<15;i++)edge();eq("R1",55);eq("R2",10);ck(ram().get(15)==55,"stable DONE test2");
 try(PrintWriter out=new PrintWriter("verification/generated/pipe_results.json")){out.printf("{\"test1_cycles\":15,\"test1_retired\":11,\"test2_store_cycle\":%d,\"test2_retire_cycle\":%d,\"test2_retired\":107,\"iterations\":10,\"branches_taken\":9,\"branches_not_taken\":1,\"assertions\":%d}%n",storeCycle,storeRetire,checks);}
 System.out.println("PASS "+checks+" assertions in Logisim Evolution4.1.0");System.exit(0);
 }catch(Throwable e){e.printStackTrace();System.exit(1);}}
}
