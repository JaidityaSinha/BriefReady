package com.briefready.backend.exception;

import com.briefready.backend.dto.request.CreateRequirementRequest;
import jakarta.validation.Valid;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GlobalExceptionHandlerTest {

    @Test
    void mapsInvalidRequestBodiesToBadRequest() throws NoSuchMethodException {
        CreateRequirementRequest request = new CreateRequirementRequest();
        BeanPropertyBindingResult bindingResult =
                new BeanPropertyBindingResult(request, "request");
        bindingResult.rejectValue("title", "NotBlank", "must not be blank");
        MethodParameter parameter = new MethodParameter(
                getClass().getDeclaredMethod(
                        "sampleEndpoint", CreateRequirementRequest.class), 0);
        MethodArgumentNotValidException exception =
                new MethodArgumentNotValidException(parameter, bindingResult);

        var response = new GlobalExceptionHandler()
                .handleValidationError(exception);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("VALIDATION_FAILED",
                response.getBody().get("error"));
        assertEquals("title: must not be blank",
                response.getBody().get("details"));
    }

    private void sampleEndpoint(
            @Valid CreateRequirementRequest request) {
    }
}
