# Settings for building the engine on this computer instead of the phone: shared by scripts/speed and scripts/host-jni.
# Include it before add_subdirectory(${BERGAMOT_SRC} ...).
if(CMAKE_SYSTEM_PROCESSOR MATCHES "arm|aarch64")
  # as on the phone: int8 and float products through ruy (on a Mac marian would take Apple Accelerate for float)
  set(USE_RUY ON CACHE BOOL "" FORCE)
  set(USE_RUY_SGEMM ON CACHE BOOL "" FORCE)
  set(USE_APPLE_ACCELERATE OFF CACHE BOOL "" FORCE)
  # Marian sets its ARM definitions for marian-fork/ only; the translator's own sources need them too (as in app/)
  add_compile_definitions(ARM FMA SSE)
  add_compile_options(-flax-vector-conversions)
endif()
if(APPLE)
  # clang 21 with the macOS 27 SDK: marian's zlib redefines fdopen, and the engine has variable-length arrays
  add_compile_options(-Dfdopen=fdopen $<$<COMPILE_LANGUAGE:CXX>:-Wno-error=vla-cxx-extension>)
endif()
