cmake_minimum_required(VERSION 3.22.1)
project(iperf3-android C)

set(IPERF_SRC "${CMAKE_CURRENT_SOURCE_DIR}/iperf/src")
set(PACKAGE_VERSION "3.21")

# Generate version.h from upstream esnet/iperf template
configure_file(
    "${IPERF_SRC}/version.h.in"
    "${CMAKE_CURRENT_BINARY_DIR}/version.h"
    @ONLY
)

if(NOT DEFINED IPERF_OUT_DIR)
    set(IPERF_OUT_DIR "${CMAKE_CURRENT_BINARY_DIR}/jniLibs")
endif()

add_executable(iperf3
    "${IPERF_SRC}/main.c"
    "${IPERF_SRC}/cjson.c"
    "${IPERF_SRC}/dscp.c"
    "${IPERF_SRC}/iperf_api.c"
    "${IPERF_SRC}/iperf_auth.c"
    "${IPERF_SRC}/iperf_client_api.c"
    "${IPERF_SRC}/iperf_error.c"
    "${IPERF_SRC}/iperf_locale.c"
    "${IPERF_SRC}/iperf_pthread.c"
    "${IPERF_SRC}/iperf_sctp.c"
    "${IPERF_SRC}/iperf_server_api.c"
    "${IPERF_SRC}/iperf_tcp.c"
    "${IPERF_SRC}/iperf_time.c"
    "${IPERF_SRC}/iperf_udp.c"
    "${IPERF_SRC}/iperf_util.c"
    "${IPERF_SRC}/net.c"
    "${IPERF_SRC}/tcp_info.c"
    "${IPERF_SRC}/timer.c"
    "${IPERF_SRC}/units.c"
)

target_include_directories(iperf3 PRIVATE
    "${CMAKE_CURRENT_SOURCE_DIR}"
    "${CMAKE_CURRENT_BINARY_DIR}"
    "${IPERF_SRC}"
)

target_compile_definitions(iperf3 PRIVATE
    HAVE_CONFIG_H
    _GNU_SOURCE
)

target_compile_options(iperf3 PRIVATE
    -fPIE
    -O2
    -g0
    "-ffile-prefix-map=${CMAKE_CURRENT_SOURCE_DIR}=."
    "-ffile-prefix-map=${CMAKE_CURRENT_BINARY_DIR}=."
    "-ffile-prefix-map=${CMAKE_ANDROID_NDK}=/ndk"
    -Wno-unused-parameter
    -Wno-sign-compare
)

target_link_options(iperf3 PRIVATE
    -pie
    -Wl,-z,max-page-size=16384
    -Wl,--build-id=none
)

# Output as libiperf3.so into the ABI directory so Android packages it in nativeLibraryDir
# and SpeedTestEngine.kt can execute it via ProcessBuilder with extractNativeLibs="true".
set_target_properties(iperf3 PROPERTIES
    OUTPUT_NAME "iperf3"
    PREFIX "lib"
    SUFFIX ".so"
    RUNTIME_OUTPUT_DIRECTORY "${IPERF_OUT_DIR}/${ANDROID_ABI}"
)

target_link_libraries(iperf3 m)
