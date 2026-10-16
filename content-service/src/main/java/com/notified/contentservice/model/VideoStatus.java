package com.notified.contentservice.model;

/*
* tracks for the video processing lifecycle
*
* FLOW:
* PENDING -> UPLOADED -> ENCODING -> ENCODED -> READY
*                                            -> FAILED
*
* */

public enum VideoStatus {
    PENDING,  //movie added but not uploaded
    UPLOADED,  // raw video uploaded to s3
    ENCODING,  //FFmpeg is encoding the video
    ENCODED, // Encoding complete
    READY, //HLS playlist ready - can be streamed
    FAILED  // encoding failed

}
