# Comparing three 16-bit CPU designs

How much does overlapping instruction execution change the cycle count? These Logisim Evolution 4.1.0 circuits implement single-cycle, multi-cycle and five-stage pipelined processors.

| Scheduled program | Multi-cycle | Pipeline |
|---|---:|---:|
| Arithmetic | 55 cycles | 15 cycles |
| Sum of 1 through 10 | 535 cycles | 129 cycles |

The sum benchmark took 406 fewer cycles in the pipeline. These are simulated cycle counts. The designs may have different clock periods. The pipeline relies on scheduled instructions to avoid data hazards and flushes younger instructions after a taken branch.

## Reproduce the comparison

Open `proj3.circ` for the single-cycle baseline, `proj3-bonus1.circ` for the multi-cycle design or `proj3-bonus2.circ` for the pipeline. The files ending in `-results.txt` record the checks for each design. The Verify classes use Logisim's internal Java APIs.

SINGLE-CYCLE CPU
1. Open proj3.circ and select SingleCycleCPU. Disable automatic ticking during setup.
2. Set Clock low; set Program to 0 for Input 1 or 1 for Input 2.
3. Pulse Reset to 1, then back to 0.
4. For Input 2, enter the RUNNING DataMemory instance (right-click the block,
   View DataMemory, or use Project > View Simulation Tree). Right-click RAM,
   Load Image, and select proj3-data.txt. Return to the parent state.
5. Apply 8 rising edges for Input 1, or 44 rising edges for Input 2. The built-in
   Clock supports Simulate menu ticks and automatic ticking. A full low-to-high
   transition counts as one edge; two half-ticks form a full cycle.
6. Inspect the register outputs and running RAM. Both programs end at byte PC
   0010 in a stable JMP DONE loop.

IMPORTANT: CPU Reset clears registers and PC but preserves data RAM. Reload
proj3-data.txt before each summation run. Use a fresh state or cleared RAM for
Input 1. Initialize the RAM in the running CPU instance, not an independent
DataMemory definition. Both instruction ROMs are already embedded; Program=0
selects the upper ROM and Program=1 selects the lower ROM.

EXPECTED REQUIRED RESULTS
Input 1, after 8 rising edges:
  R0–R7 = 0000 0006 0005 000B 0001 0004 0007 000B
  RAM[0004] = 000B; PC = 0010
Input 2, after 44 rising edges:
  R0–R7 = 0000 0037 000A 000A 000A 0000 0000 0000
  RAM[0000..0009] = 0001 through 000A; RAM[000F] = 0037; PC = 0010
  Exactly 10 loop iterations, 9 taken BNEs, and 1 not-taken BNE.

BONUS CPUS
Open proj3-bonus1.circ or proj3-bonus2.circ. Both embed exactly the same scheduled
bonus instruction images. Program=0 selects arithmetic; Program=1 selects sum.
Set the manual Clock input pin to 0, pulse Reset, and load the running data RAM
for the sum test. Each Clock 0->1 transition counts as one cycle; set it back to
0 before the next rising edge. These bonus tops use input pins for their clock,
so automatic Simulate ticks do not drive them. The included test harnesses can
automate the required cycles.
  Multi-cycle: arithmetic 55 cycles; sum 535 cycles (RAM write at 534)
  Pipeline:   arithmetic 15 cycles; sum 129 cycles (RAM write at 128)
Completion is the WB/completion edge of the last required instruction, excluding
repeated DONE jumps. The same-program speedups are 55/15 = 3.667 and 535/129 = 4.147
assuming equal clock periods.

The pipeline has no forwarding or automatic data-hazard detection; use its
scheduled bonus input images. Taken BNE/JMP instructions resolve in EX and flush
the two younger instructions. A speculative fetch PC beyond DONE is normal;
those instructions never commit. Registers and RAM remain stable.

DESIGN CONVENTIONS
PC is byte-addressed; instruction ROM address is PC>>1. Data RAM is word-addressed.
BNE/JMP use signed word offsets relative to PC+2. ADDI sign-extends imm5; ANDI and
LW/SW zero-extend it. R0 is writable and the programs preserve it as zero.
Chosen extension opcodes: ANDI=09, BNE=11, JMP=18, NOP=1F (F800 instruction).

