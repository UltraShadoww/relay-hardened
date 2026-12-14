cmake_minimum_required(VERSION 3.22.1)
project(netlock C)
add_library(netlock SHARED netlock.c)
target_link_options(netlock PRIVATE -Wl,-z,max-page-size=16384)
