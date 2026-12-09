# Distributed under the OSI-approved BSD 3-Clause License.  See accompanying
# file Copyright.txt or https://cmake.org/licensing for details.

cmake_minimum_required(VERSION 3.22.1-g37088a8)

# We name the project and the target for the ExternalProject_Add() call
# to something that will highlight to the user what we are working on if
# something goes wrong and an error message is produced.

project(whisper_cpp-populate NONE)


# Pass through things we've already detected in the main project to avoid
# paying the cost of redetecting them again in ExternalProject_Add()
set(GIT_EXECUTABLE [==[/usr/local/bin/git]==])
set(GIT_VERSION_STRING [==[2.56.0]==])
set_property(GLOBAL PROPERTY _CMAKE_FindGit_GIT_EXECUTABLE_VERSION
  [==[/usr/local/bin/git;2.56.0]==]
)


include(ExternalProject)
ExternalProject_Add(whisper_cpp-populate
                     "UPDATE_DISCONNECTED" "False" "GIT_REPOSITORY" "https://github.com/ggml-org/whisper.cpp.git" "GIT_TAG" "v1.9.6" "GIT_SHALLOW" "TRUE"
                    SOURCE_DIR          "/workspaces/Voice_EXApp/app/.cxx/RelWithDebInfo/2w3s5vo4/armeabi-v7a/_deps/whisper_cpp-src"
                    BINARY_DIR          "/workspaces/Voice_EXApp/app/.cxx/RelWithDebInfo/2w3s5vo4/armeabi-v7a/_deps/whisper_cpp-build"
                    CONFIGURE_COMMAND   ""
                    BUILD_COMMAND       ""
                    INSTALL_COMMAND     ""
                    TEST_COMMAND        ""
                    USES_TERMINAL_DOWNLOAD  YES
                    USES_TERMINAL_UPDATE    YES
)


