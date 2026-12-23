package com.byteboxcodes.byteboxbackend.service;

import com.byteboxcodes.byteboxbackend.dto.CodeSpeedCompleteRequest;
import com.byteboxcodes.byteboxbackend.dto.CodeSpeedCompleteResponse;
import com.byteboxcodes.byteboxbackend.dto.CodeSpeedStateResponse;

public interface CodeSpeedService {

    CodeSpeedStateResponse getState();

    CodeSpeedCompleteResponse completeLevel(CodeSpeedCompleteRequest request);
}
