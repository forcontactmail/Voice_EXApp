
if(NOT "/workspaces/Voice_EXApp/app/.cxx/RelWithDebInfo/2w3s5vo4/armeabi-v7a/_deps/whisper_cpp-subbuild/whisper_cpp-populate-prefix/src/whisper_cpp-populate-stamp/whisper_cpp-populate-gitinfo.txt" IS_NEWER_THAN "/workspaces/Voice_EXApp/app/.cxx/RelWithDebInfo/2w3s5vo4/armeabi-v7a/_deps/whisper_cpp-subbuild/whisper_cpp-populate-prefix/src/whisper_cpp-populate-stamp/whisper_cpp-populate-gitclone-lastrun.txt")
  message(STATUS "Avoiding repeated git clone, stamp file is up to date: '/workspaces/Voice_EXApp/app/.cxx/RelWithDebInfo/2w3s5vo4/armeabi-v7a/_deps/whisper_cpp-subbuild/whisper_cpp-populate-prefix/src/whisper_cpp-populate-stamp/whisper_cpp-populate-gitclone-lastrun.txt'")
  return()
endif()

execute_process(
  COMMAND ${CMAKE_COMMAND} -E rm -rf "/workspaces/Voice_EXApp/app/.cxx/RelWithDebInfo/2w3s5vo4/armeabi-v7a/_deps/whisper_cpp-src"
  RESULT_VARIABLE error_code
  )
if(error_code)
  message(FATAL_ERROR "Failed to remove directory: '/workspaces/Voice_EXApp/app/.cxx/RelWithDebInfo/2w3s5vo4/armeabi-v7a/_deps/whisper_cpp-src'")
endif()

# try the clone 3 times in case there is an odd git clone issue
set(error_code 1)
set(number_of_tries 0)
while(error_code AND number_of_tries LESS 3)
  execute_process(
    COMMAND "/usr/local/bin/git"  clone --no-checkout --depth 1 --no-single-branch --config "advice.detachedHead=false" "https://github.com/ggml-org/whisper.cpp.git" "whisper_cpp-src"
    WORKING_DIRECTORY "/workspaces/Voice_EXApp/app/.cxx/RelWithDebInfo/2w3s5vo4/armeabi-v7a/_deps"
    RESULT_VARIABLE error_code
    )
  math(EXPR number_of_tries "${number_of_tries} + 1")
endwhile()
if(number_of_tries GREATER 1)
  message(STATUS "Had to git clone more than once:
          ${number_of_tries} times.")
endif()
if(error_code)
  message(FATAL_ERROR "Failed to clone repository: 'https://github.com/ggml-org/whisper.cpp.git'")
endif()

execute_process(
  COMMAND "/usr/local/bin/git"  checkout v1.9.6 --
  WORKING_DIRECTORY "/workspaces/Voice_EXApp/app/.cxx/RelWithDebInfo/2w3s5vo4/armeabi-v7a/_deps/whisper_cpp-src"
  RESULT_VARIABLE error_code
  )
if(error_code)
  message(FATAL_ERROR "Failed to checkout tag: 'v1.9.6'")
endif()

set(init_submodules TRUE)
if(init_submodules)
  execute_process(
    COMMAND "/usr/local/bin/git"  submodule update --recursive --init 
    WORKING_DIRECTORY "/workspaces/Voice_EXApp/app/.cxx/RelWithDebInfo/2w3s5vo4/armeabi-v7a/_deps/whisper_cpp-src"
    RESULT_VARIABLE error_code
    )
endif()
if(error_code)
  message(FATAL_ERROR "Failed to update submodules in: '/workspaces/Voice_EXApp/app/.cxx/RelWithDebInfo/2w3s5vo4/armeabi-v7a/_deps/whisper_cpp-src'")
endif()

# Complete success, update the script-last-run stamp file:
#
execute_process(
  COMMAND ${CMAKE_COMMAND} -E copy
    "/workspaces/Voice_EXApp/app/.cxx/RelWithDebInfo/2w3s5vo4/armeabi-v7a/_deps/whisper_cpp-subbuild/whisper_cpp-populate-prefix/src/whisper_cpp-populate-stamp/whisper_cpp-populate-gitinfo.txt"
    "/workspaces/Voice_EXApp/app/.cxx/RelWithDebInfo/2w3s5vo4/armeabi-v7a/_deps/whisper_cpp-subbuild/whisper_cpp-populate-prefix/src/whisper_cpp-populate-stamp/whisper_cpp-populate-gitclone-lastrun.txt"
  RESULT_VARIABLE error_code
  )
if(error_code)
  message(FATAL_ERROR "Failed to copy script-last-run stamp file: '/workspaces/Voice_EXApp/app/.cxx/RelWithDebInfo/2w3s5vo4/armeabi-v7a/_deps/whisper_cpp-subbuild/whisper_cpp-populate-prefix/src/whisper_cpp-populate-stamp/whisper_cpp-populate-gitclone-lastrun.txt'")
endif()

