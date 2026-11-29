package com.gramam.api.schemes;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** Exercises controller and service together. */
@SpringBootTest
@AutoConfigureMockMvc
class SchemesApiIntegrationTests {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void listsAllSchemes() throws Exception {
		mockMvc.perform(get("/api/v1/schemes"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(12))
				.andExpect(jsonPath("$[0].id").exists());
	}

	@Test
	void returnsSchemeDetail() throws Exception {
		mockMvc.perform(get("/api/v1/schemes/pm-kisan"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("PM-KISAN (Pradhan Mantri Kisan Samman Nidhi)"))
				.andExpect(jsonPath("$.eligibility").isNotEmpty())
				.andExpect(jsonPath("$.documentsRequired").isNotEmpty());
	}

	@Test
	void unknownSchemeIs404() throws Exception {
		mockMvc.perform(get("/api/v1/schemes/nope")).andExpect(status().isNotFound());
	}
}
