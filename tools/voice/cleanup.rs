// SPDX-License-Identifier: Apache-2.0
#![no_std]
mod acoustic;
#[panic_handler]
fn panic(_: &core::panic::PanicInfo) -> ! {
    core::arch::wasm32::unreachable()
}

#[repr(C)]
pub struct State {
    pub start_ms: i64,
    pub end_ms: i64,
    time: i64,
    prev: i32,
    y: i32,
    floor: i32,
    gain: i32,
    speech: i32,
    quiet: i32,
}
#[no_mangle]
pub extern "C" fn voice_init(s: &mut State) {
    *s = State {
        start_ms: -1,
        end_ms: -1,
        time: 0,
        prev: 0,
        y: 0,
        floor: 100,
        gain: 256,
        speech: 0,
        quiet: 0,
    };
}
#[no_mangle]
pub extern "C" fn voice_frame(s: &mut State, pcm: &mut [i16; 320]) {
    // Replay the filter after estimating level to avoid a frame of scratch RAM.
    let (mut prev, mut y) = (s.prev, s.y);
    let mut sum = 0;
    for &v in pcm.iter() {
        let x = v as i32;
        y = x - prev + 97 * y / 100;
        prev = x;
        sum += y.abs();
    }
    let level = sum / 320;
    let target = if level > 250.max(3 * s.floor) {
        s.quiet = 0;
        s.speech = (s.speech + 1).min(3);
        if s.speech == 3 && s.start_ms < 0 {
            s.start_ms = s.time - 40;
        }
        (768000 / level.max(1)).clamp(128, 768)
    } else {
        s.floor = ((31 * s.floor + level) / 32).clamp(30, 500);
        s.speech = 0;
        if s.start_ms >= 0 && s.end_ms < 0 {
            s.quiet += 1;
            if s.quiet == 45 {
                s.end_ms = s.time + 20;
            }
        }
        64
    };
    s.gain = (3 * s.gain + target) / 4;
    for v in pcm {
        let x = *v as i32;
        s.y = x - s.prev + 97 * s.y / 100;
        s.prev = x;
        let z = s.y * s.gain / 256;
        *v = if z.abs() > 26000 {
            z.signum() * (26000 + (z.abs() - 26000) / 4).min(32767)
        } else {
            z
        } as i16;
    }
    s.time += 20;
}
// Fresh Wasm instance per utterance. The host only writes to this frame.
static mut FRAME: [i16; 320] = [0; 320];
static mut STATE: State = State { start_ms: -1, end_ms: -1, time: 0, prev: 0, y: 0,
    floor: 100, gain: 256, speech: 0, quiet: 0 };
#[no_mangle]
pub fn frame_address() -> *mut i16 { core::ptr::addr_of_mut!(FRAME).cast() }
#[no_mangle]
pub fn clean_frame() {
    // Single-threaded, no imports or callbacks can re-enter the processor.
    unsafe { voice_frame(&mut *core::ptr::addr_of_mut!(STATE), &mut *core::ptr::addr_of_mut!(FRAME)); }
}
