cmake_minimum_required(VERSION 3.20)
project(connector C CXX ASM)

set(OGG_INCLUDE_DIR "${SOURCES}/ogg/include" CACHE PATH "")
set(OGG_LIBRARY ogg CACHE STRING "")

add_subdirectory("${SOURCES}/opus" opus EXCLUDE_FROM_ALL)
add_subdirectory("${SOURCES}/ogg" ogg EXCLUDE_FROM_ALL)
add_subdirectory("${SOURCES}/vorbis" vorbis EXCLUDE_FROM_ALL)
add_subdirectory("${SOURCES}/samplerate" samplerate EXCLUDE_FROM_ALL)
add_subdirectory("${SOURCES}/fdk-aac" fdk-aac EXCLUDE_FROM_ALL)
add_subdirectory("${SOURCES}/mpg123/ports/cmake" mpg123 EXCLUDE_FROM_ALL)

if(WIN32)
	set(STATISTICS win/statistics.c)
elseif(NOT APPLE)
	set(STATISTICS linux/statistics.c)
endif()

list(TRANSFORM STATISTICS PREPEND connector/)
add_library(connector OBJECT connector/fdk-aac.c connector/mpg123.c connector/opus.c connector/samplerate.c connector/vorbis.c ${STATISTICS})
target_include_directories(connector PRIVATE ${JNI_INCLUDE} "${SOURCES}/fdk-aac/libSYS/include" "${SOURCES}/fdk-aac/libAACdec/include")
target_link_libraries(connector PRIVATE opus vorbis samplerate fdk-aac libmpg123)
add_custom_target(libraries DEPENDS connector opus ogg vorbis samplerate fdk-aac libmpg123)
