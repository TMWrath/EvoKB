#!/bin/sh
# SPDX-License-Identifier: Apache-2.0
set -eu
cd "$(dirname "$0")/../.."
rustc --target wasm32-unknown-unknown --crate-type cdylib -C opt-level=z -C panic=abort -C strip=symbols -C link-arg=-zstack-size=16384 tools/voice/cleanup.rs -o app/src/main/assets/voice/cleanup.wasm
