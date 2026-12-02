fn main() {
    println!("cargo:rerun-if-changed=build.rs");

    let target_os = std::env::var("CARGO_CFG_TARGET_OS").unwrap_or_default();
    let target_arch = std::env::var("CARGO_CFG_TARGET_ARCH").unwrap_or_default();

    // Android 15+ 64-bit devices can boot with 16 KB memory pages. Passing these linker
    // flags ensures all PT_LOAD and RELRO segments in libwhatsbridge_rs.so are 16 KB
    // aligned even when built with NDK r27 or when RUSTFLAGS is overridden externally.
    if target_os == "android" && matches!(target_arch.as_str(), "aarch64" | "x86_64") {
        println!("cargo:rustc-link-arg=-Wl,-z,max-page-size=16384");
        println!("cargo:rustc-link-arg=-Wl,-z,common-page-size=16384");
    }
}
