package com.codewintage.backend;
import com.codewintage.backend.document.UploadScanner;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
class UploadScannerTests {
    @Test void scannerIsFailClosedInProduction(){
        var scanner=new UploadScanner(true,"",3310);
        assertThat(scanner.health().getStatus().getCode()).isEqualTo("DOWN");
        assertThatThrownBy(()->scanner.scan(new byte[]{1,2,3})).isInstanceOf(ResponseStatusException.class);
    }
    @Test void localDevelopmentCanRunWithoutScanner(){
        var scanner=new UploadScanner(false,"",3310);
        assertThat(scanner.health().getStatus().getCode()).isEqualTo("UP");
        assertThatCode(()->scanner.scan(new byte[]{1,2,3})).doesNotThrowAnyException();
    }
}
