package com.gramam.api.schemes.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gramam.api.schemes.model.Scheme;
import com.gramam.api.schemes.service.SchemeService;

@RestController
@RequestMapping("/api/v1/schemes")
public class SchemeController {

	private final SchemeService schemeService;

	public SchemeController(SchemeService schemeService) {
		this.schemeService = schemeService;
	}

	/** Returns every scheme (no paging or filtering). */
	@GetMapping
	public List<Scheme> list() {
		return schemeService.getAll();
	}

	@GetMapping("/{id}")
	public Scheme get(@PathVariable("id") String id) {
		return schemeService.getById(id);
	}
}
