package com.gramam.api.schemes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.gramam.api.schemes.exception.SchemeNotFoundException;
import com.gramam.api.schemes.model.Scheme;
import com.gramam.api.schemes.model.SchemeLevel;

class SchemeServiceTests {

	private final SchemeService service = new SchemeService();

	@Test
	void sampleDataHasUniqueIdsAndBothLevels() {
		List<Scheme> all = service.getAll();

		assertThat(all).hasSize(12);
		assertThat(all).extracting(Scheme::id).doesNotHaveDuplicates();
		assertThat(all).extracting(Scheme::level).contains(SchemeLevel.CENTRAL, SchemeLevel.STATE);
	}

	@Test
	void stateSchemesNameTheirStateAndCentralSchemesDoNot() {
		for (Scheme scheme : service.getAll()) {
			if (scheme.level() == SchemeLevel.STATE) {
				assertThat(scheme.state()).as(scheme.id()).isNotBlank();
			}
			else {
				assertThat(scheme.state()).as(scheme.id()).isNull();
			}
		}
	}

	@Test
	void everySchemeHasTheFieldsTheUiNeeds() {
		for (Scheme scheme : service.getAll()) {
			assertThat(scheme.name()).as(scheme.id()).isNotBlank();
			assertThat(scheme.description()).as(scheme.id()).isNotBlank();
			assertThat(scheme.eligibility()).as(scheme.id()).isNotEmpty();
			assertThat(scheme.benefits()).as(scheme.id()).isNotEmpty();
			assertThat(scheme.documentsRequired()).as(scheme.id()).isNotEmpty();
		}
	}

	@Test
	void getByIdReturnsTheScheme() {
		assertThat(service.getById("mgnrega").name()).startsWith("MGNREGA");
	}

	@Test
	void getByIdThrowsWhenMissing() {
		assertThatThrownBy(() -> service.getById("nope"))
				.isInstanceOf(SchemeNotFoundException.class)
				.hasMessageContaining("nope");
	}
}
