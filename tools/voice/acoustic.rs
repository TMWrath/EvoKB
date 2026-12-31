// SPDX-License-Identifier: Apache-2.0
// Fixed buffers for 30 s of dictation and a six-second reference, 50 frames/s.
static mut LIVE: [[i8;16]; 1500] = [[0;16]; 1500];
static mut EXAMPLE: [[i8;16]; 300] = [[0;16]; 300];
#[no_mangle]
pub fn live_address() -> *mut i8 { core::ptr::addr_of_mut!(LIVE).cast() }
#[no_mangle]
pub fn example_address() -> *mut i8 { core::ptr::addr_of_mut!(EXAMPLE).cast() }

// Subsequence dynamic time warping. Constrain speaking rate to 0.5–2x.
#[no_mangle]
pub fn voice_distance(n: usize, m: usize) -> f32 {
    if n > 1500 || m > 300 || m < 6 || n < m/2 { return 2.0; }
    // Single-threaded Wasm, no imports or re-entry during comparison.
    let live = unsafe { &*core::ptr::addr_of!(LIVE) };
    let example = unsafe { &*core::ptr::addr_of!(EXAMPLE) };
    let mut rows = [[10000.0f32;301];3];
    let mut best = 10000.0f32;
    for i in 1..=n {
        let current = i%3;
        let prev = (i+2)%3;
        let older = (i+1)%3;
        rows[current][0] = 0.0;
        rows[prev][0] = 0.0;
        for j in 1..=m {
            let mut dot = 0i32;
            for k in 0..16 { dot += live[i-1][k] as i32 * example[j-1][k] as i32; }
            let cost = (1.0 - dot as f32 / 14400.0).max(0.0);
            let mut value = rows[prev][j-1] + cost;
            if i >= 2 { value = value.min(rows[older][j-1] + cost + 0.045); }
            if j >= 2 { value = value.min(rows[prev][j-2] + 2.0*cost + 0.045); }
            rows[current][j] = value;
        }
        best = best.min(rows[current][m]);
    }
    best / m as f32
}
