import java.io.*;import java.util.*;import java.awt.image.*;import java.awt.*;import javax.imageio.ImageIO;
import com.cburch.logisim.file.*;import com.cburch.logisim.circuit.*;import com.cburch.logisim.comp.*;import com.cburch.logisim.data.*;import com.cburch.logisim.proj.*;import com.cburch.logisim.std.wiring.*;import com.cburch.logisim.std.memory.*;import com.cburch.logisim.instance.*;
public class VerifySingle {
 static LogisimFile f;static Project p;static CircuitState st;static Map<String,com.cburch.logisim.comp.Component> pins=new HashMap<>();static int checks=0,ticks=0;
 static void circuit(String n){st=CircuitState.createRootState(p,f.getCircuit(n),Thread.currentThread());pins.clear();for(var c:st.getCircuit().getNonWires())if(c.getFactory() instanceof Pin)pins.put(c.getAttributeSet().getValue(StdAttr.LABEL),c);ticks=0;}
 static void set(String n,int v){var c=pins.get(n);if(c==null)throw new RuntimeException("no pin "+n);Pin.FACTORY.driveInputPin(st.getInstanceState(c),Value.createKnown(c.getEnd(0).getWidth(),v));st.markComponentAsDirty(c);}
 static void prop(){st.getPropagator().propagate();if(st.getPropagator().isOscillating())throw new RuntimeException("oscillation");}
 static int get(String n){Value v=Pin.FACTORY.getValue(st.getInstanceState(pins.get(n)));if(!v.isFullyDefined())throw new RuntimeException(n+" undefined: "+v);return (int)v.toLongValue();}
 static void eq(String n,int v){if(get(n)!=v)throw new RuntimeException("FAIL "+n+": expected "+Integer.toHexString(v)+" got "+Integer.toHexString(get(n)));checks++;}
 static void check(boolean b,String msg){checks++;if(!b)throw new RuntimeException(msg);}
 static void zeros(){for(String n:pins.keySet())if(Pin.FACTORY.isInputPin(Instance.getInstanceFor(pins.get(n))))set(n,0);prop();}
 static void reset(){set("Reset",1);prop();set("Reset",0);prop();}
 static void clk(int n){for(var c:st.getCircuit().getNonWires())if(c.getFactory() instanceof Clock){Clock.tick(st,n,c);st.markComponentAsDirty(c);}prop();}
 static void edge(){if(pins.containsKey("Clock")){set("Clock",0);prop();set("Clock",1);prop();}else{clk(0);clk(1);}}
 static CircuitState child(CircuitState s,String name){for(var c:s.getCircuit().getNonWires())if(c.getFactory() instanceof SubcircuitFactory sf && sf.getSubcircuit().getName().equals(name))return sf.getSubstate(s,c);throw new RuntimeException("missing "+name);}
 static MemContents ram(){var s=child(st,"DataMemory");for(var c:s.getCircuit().getNonWires())if(c.getFactory() instanceof Ram r)return r.getContents(s.getInstanceState(c));throw new RuntimeException("RAM missing");}
 static void rom(int[] vals){var s=child(st,"InstructionMemory");for(var c:s.getCircuit().getNonWires())if(c.getFactory() instanceof Rom){String lab=c.getAttributeSet().getValue(StdAttr.LABEL);if(c.getLocation().getY()==110){var m=Rom.getMemContents(Instance.getInstanceFor(c));m.clear();for(int i=0;i<vals.length;i++)m.set(i,vals[i]);s.markComponentAsDirty(c);}}prop();}
 static void capture(CircuitState cs,String path)throws Exception{Circuit c=cs.getCircuit();Bounds b=c.getBounds();int m=30,scale=2;BufferedImage img=new BufferedImage((b.getWidth()+2*m+90)*scale,(b.getHeight()+2*m)*scale,BufferedImage.TYPE_INT_RGB);Graphics2D g=img.createGraphics();g.setColor(Color.WHITE);g.fillRect(0,0,img.getWidth(),img.getHeight());g.scale(scale,scale);g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.translate(m-b.getX(),m-b.getY());g.setColor(Color.BLACK);ComponentDrawContext ctx=new ComponentDrawContext(new javax.swing.JPanel(),c,cs,g,g,false);ctx.setShowState(true);c.draw(ctx,null);g.dispose();ImageIO.write(img,"png",new File(path));}
 static void cap(String name)throws Exception{capture(st,"verification/generated/"+name+".png");}
 static int im(int op,int d,int a,int v){return op<<11|d<<8|a<<5|(v&31);}
 static int r(int op,int d,int a,int b){return op<<11|d<<8|a<<5|b<<2;}
 static int j(int off){return 24<<11|(off&2047);}
 public static void main(String[] args)throws Exception{try{
  Loader l=new Loader(null){public void showError(String s){throw new RuntimeException(s);}};f=l.openLogisimFile(new File("proj3.circ"));p=new Project(f);
  circuit("SingleCycleCPU");zeros();clk(0);reset();eq("PC",0);eq("Instruction",0x4106);
  int[] expected={6,5,11,1,4,7,11,11};String[] out={"R1","R2","R3","R4","R5","R6","MemoryWord","R7"};
  for(int i=0;i<8;i++){int instr=get("Instruction");edge();eq("PC",2*(i+1));if(i==6)check(ram().get(4)==11,"SW Mem4");else eq(out[i],expected[i]);System.out.printf("TEST1 edge %d IR=%04X PC=%04X R1=%04X R2=%04X R3=%04X R4=%04X R5=%04X R6=%04X R7=%04X Mem4=%04X%n",i+1,instr,get("PC"),get("R1"),get("R2"),get("R3"),get("R4"),get("R5"),get("R6"),get("R7"),ram().get(4));}
  cap("single_test1");for(String n:new String[]{"InstructionMemory","RegisterFile","DataMemory"})capture(child(st,n),"verification/generated/single_test1_"+n+".png");for(int i=0;i<3;i++){edge();eq("PC",16);eq("R7",11);}
  // Fresh simulator state, array values loaded into the actual RAM component.
  circuit("SingleCycleCPU");zeros();clk(0);set("Program",1);reset();for(int a=0;a<10;a++)ram().set(a,a+1);prop();capture(child(st,"DataMemory"),"verification/generated/single_test2_initial_RAM.png");
  int loops=0,taken=0,notTaken=0;
  for(int e=1;e<=44;e++){int pc=get("PC"),ir=get("Instruction");if(pc==6)loops++;if(pc==12){if(get("TakeBranch")==1)taken++;else notTaken++;}edge();if(pc==12)System.out.printf("TEST2 iteration %d edge %d sum=%04X index=%04X nextPC=%04X%n",loops,e,get("R1"),get("R2"),get("PC"));}
  eq("PC",16);eq("R1",55);eq("R2",10);eq("R3",10);eq("R4",10);for(int i=0;i<10;i++)check(ram().get(i)==i+1,"array changed "+i);check(ram().get(15)==55,"Mem15 not55");check(loops==10&&taken==9&&notTaken==1,"loop count");
  cap("single_test2");for(String n:new String[]{"InstructionMemory","RegisterFile","DataMemory","Control","ProgramCounter","PCUpdate","InstructionDecode","ALU_16bit"})capture(child(st,n),"verification/generated/single_test2_"+n+".png");for(int i=0;i<4;i++){edge();eq("PC",16);eq("R1",55);check(ram().get(15)==55,"termination memory");}
  System.out.println("TEST2 PASS: result edge44; loops=10 taken=9 untaken=1; Mem[15]=0037; DONE PC=0010 stable");
  // Exhaustive opcode control validation and edge-case datapath instruction program.
  circuit("Control");zeros();int[] ctl={0xA4,0xAD,0xA0,0xA2,0xB8,0xAF,0,0,0x84,0x2080,0x21c4,0x2a04,0,0,0,0,0,0xc2d,0,0,0,0,0,0,0x1000,0,0,0,0,0,0,0};for(int i=0;i<32;i++){set("Opcode",i);prop();eq("ControlWord",ctl[i]);}System.out.println("CONTROL all32 opcodes PASS");
  circuit("ALU_16bit");zeros();java.util.Random rng=new java.util.Random(32026);int[] vals={0,1,15,16,0x7fff,0x8000,0xffff,0xaaaa,0x5555};for(int op:new int[]{0,2,4,13,15,24})for(int i=0;i<1081;i++){int a=i<81?vals[i/9]:rng.nextInt(65536),b=i<81?vals[i%9]:rng.nextInt(65536);set("A",a);set("B",b);set("ALUControl",op);prop();int v=switch(op){case 0->a&b;case 2->a|b;case 4->(a+b)&65535;case 13->(a-b)&65535;case 15->(short)a<(short)b?1:0;default->~(a|b)&65535;};eq("Result",v);eq("Zero",v==0?1:0);}System.out.println("ALU 6486 edge/random cases PASS");
  circuit("SingleCycleCPU");zeros();clk(0);reset();rom(new int[]{im(8,1,0,-1),im(9,2,1,31),r(5,3,1,0),r(5,4,0,1),im(8,5,0,-16),im(11,1,5,0),im(10,6,5,0),j(1),im(8,7,0,1),im(8,7,0,7),0xf800,j(-1)});
  for(int i=0;i<10;i++)edge();eq("R1",65535);eq("R2",31);eq("R3",1);eq("R4",0);eq("R5",65520);eq("R6",65535);eq("R7",7);eq("PC",22);check(ram().get(65520)==65535,"full addr highword");edge();eq("PC",22);System.out.println("EXTRA signed ADDI/SLT, zero-extended ANDI, full16-bit word RAM, forward JMP, NOP PASS");
  circuit("PCUpdate");zeros();set("PC",0xfffe);prop();eq("NextPC",0);set("PC",0x20);set("BranchOffset",0xffe0);set("Branch",1);set("Zero",0);prop();eq("NextPC",2);set("Zero",1);prop();eq("NextPC",0x22);set("Jump",1);set("JumpOffset",0xfffe);prop();eq("NextPC",0x20);System.out.println("PC wrap, signed targets, taken/untaken select PASS");
  System.out.println("PASS "+checks+" assertions on actual Logisim Evolution 4.1.0 circuits.");System.exit(0);
 }catch(Throwable e){e.printStackTrace();System.exit(1);}}
}
