package com.gramam.api.schemes.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.gramam.api.auth.config.AuthConfig;
import com.gramam.api.auth.config.SecurityConfig;
import com.gramam.api.schemes.exception.SchemeNotFoundException;
import com.gramam.api.schemes.model.Scheme;
import com.gramam.api.schemes.model.SchemeLevel;
import com.gramam.api.schemes.service.SchemeService;

@WebMvcTest(SchemeController.class)
// The real security rules: schemes must stay readable without signing in.
@Import({ AuthConfig.class, SecurityConfig.class })
class SchemeControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private SchemeService schemeService;

	private static Scheme scheme(String id) {
		return new Scheme(id, "Name " + id, "short", "long", SchemeLevel.CENTRAL, null, "MoRD",
				"Employment", List.of("jobs"), List.of("adult"), List.of("100 days"), List.of("Aadhaar"), null);
	}

	@Test
	void listReturnsAllSchemesAsAPlainArray() throws Exception {
		given(schemeService.getAll()).willReturn(List.of(scheme("a"), scheme("b")));

		mockMvc.perform(get("/api/v1/schemes"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].id").value("a"))
				.andExpect(jsonPath("$[1].id").value("b"));
	}

	@Test
	void getReturnsTheScheme() throws Exception {
		given(schemeService.getById("mgnrega")).willReturn(scheme("mgnrega"));

		mockMvc.perform(get("/api/v1/schemes/mgnrega"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value("mgnrega"))
				.andExpect(jsonPath("$.level").value("CENTRAL"))
				.andExpect(jsonPath("$.benefits[0]").value("100 days"));
	}

	@Test
	void getReturnsProblemDetailWhenMissing() throws Exception {
		given(schemeService.getById("nope")).willThrow(new SchemeNotFoundException("nope"));

		mockMvc.perform(get("/api/v1/schemes/nope"))
				.andExpect(status().isNotFound())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Scheme not found"))
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.detail").value("No scheme found with id 'nope'"));
	}
}
