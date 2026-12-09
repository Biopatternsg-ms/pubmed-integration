/*
 * Copyright © 2026 biopatternsg (biopatternsg@gmail.com)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.biopatternsg.infrastructure.adapters.in.restcontrollers;

import com.biopatternsg.domain.ports.in.BuildPubmedPairs;
import com.biopatternsg.domain.ports.in.SearchPubmedByPairs;
import com.biopatternsg.domain.ports.in.SearchPubtatorByPmids;
import com.biopatternsg.domain.ports.in.GenerateKbForPipeline;
import com.biopatternsg.domain.ports.in.GenerateAlignedObjects;
import com.biopatternsg.domain.ports.in.GetPaginatedKbObjects;
import com.biopatternsg.domain.ports.in.GetKbObjectByName;
import com.biopatternsg.domain.ports.in.GetKbEventsByTerm;
import com.biopatternsg.domain.ports.in.GetKbEventsByPipeline;
import com.biopatternsg.domain.ports.in.GetKbEventsByRestriction;
import com.biopatternsg.domain.ports.in.GetAllKbObjectsByPipeline;
import com.biopatternsg.domain.ports.in.UpdateKbObjectRoles;
import com.biopatternsg.domain.ports.in.ResetKbObjectRoles;
import com.biopatternsg.domain.ports.in.GetAlignedResults;
import com.biopatternsg.domain.ports.in.GetPublicationsByPmids;
import com.biopatternsg.domain.ports.in.SaveKbConfig;
import com.biopatternsg.domain.ports.in.GetKbConfig;
import com.biopatternsg.domain.ports.in.FindRoles;
import com.biopatternsg.domain.ports.in.GetBiologicalObjects;
import com.biopatternsg.domain.ports.in.UpdateBiologicalObjects;
import com.biopatternsg.domain.ports.in.ResetBiologicalObjectsRoles;
import com.biopatternsg.domain.model.ExpertObjectConfig;
import com.biopatternsg.domain.model.FindRolesCommand;
import com.biopatternsg.domain.model.KbConfigSaveResult;
import com.biopatternsg.domain.model.SaveKbConfigCommand;
import com.biopatternsg.domain.model.UpdateBiologicalObjectsCommand;
import com.biopatternsg.infrastructure.adapters.dtos.BuildPairsRequest;
import com.biopatternsg.infrastructure.adapters.dtos.FindRolesRequest;
import com.biopatternsg.infrastructure.adapters.dtos.GenerateAlignedObjectsRequest;
import com.biopatternsg.infrastructure.adapters.dtos.KbConfigRequest;
import com.biopatternsg.infrastructure.adapters.dtos.UpdateBiologicalObjectsRequest;
import com.biopatternsg.infrastructure.mapper.ExpertObjectConfigMapper;
import com.biopatternsg.infrastructure.mapper.KbConfigMapper;
import com.biopatternsg.infrastructure.mapper.KbObjectMapper;
import com.biopatternsg.infrastructure.adapters.dtos.SearchPairsByPipelineRequest;
import com.biopatternsg.infrastructure.adapters.dtos.SearchPubtatorByPipelineRequest;
import com.biopatternsg.infrastructure.adapters.dtos.GetPublicationsByPmidsRequest;
import com.biopatternsg.infrastructure.adapters.dtos.KbEventsByRestrictionRequest;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.control.ActivateRequestContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.core.Response;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import com.biopatternsg.domain.util.LogSanitizer;
import com.biopatternsg.infrastructure.session.SessionUtils;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Slf4j
@ApplicationScoped
@RequiredArgsConstructor
@Path("/pubmed")
public class PubmedController {

    private final BuildPubmedPairs buildPubmedPairs;
    private final SearchPubmedByPairs searchPubmedByPairs;
    private final SearchPubtatorByPmids searchPubtatorByPmids;
    private final GenerateKbForPipeline generateKbForPipeline;
    private final GenerateAlignedObjects generateAlignedObjects;
    private final GetPaginatedKbObjects getPaginatedKbObjects;
    private final GetKbObjectByName getKbObjectByName;
    private final GetKbEventsByTerm getKbEventsByTerm;
    private final GetKbEventsByPipeline getKbEventsByPipeline;
    private final GetKbEventsByRestriction getKbEventsByRestriction;
    private final GetAllKbObjectsByPipeline getAllKbObjectsByPipeline;
    private final UpdateKbObjectRoles updateKbObjectRoles;
    private final ResetKbObjectRoles resetKbObjectRoles;
    private final GetAlignedResults getAlignedResults;
    private final GetPublicationsByPmids getPublicationsByPmids;
    private final SaveKbConfig saveKbConfig;
    private final GetKbConfig getKbConfig;
    private final FindRoles findRoles;
    private final GetBiologicalObjects getBiologicalObjects;
    private final UpdateBiologicalObjects updateBiologicalObjects;
    private final ResetBiologicalObjectsRoles resetBiologicalObjectsRoles;
    private final Executor executor;
    private final SessionUtils sessionUtils;

    @POST
    @Path("/build-pairs")
    @ActivateRequestContext
    public Response buildPubmedPairs(@Valid BuildPairsRequest buildPairsRequest) {

        String userId = sessionUtils.getUserId();
        runAsyncTask("building pubmed pairs", () ->
                buildPubmedPairs.execute(new com.biopatternsg.domain.model.BuildPubmedPairsCommand(
                        buildPairsRequest.pipelineId(),
                        buildPairsRequest.useOnlyPrincipalName(),
                        buildPairsRequest.levels(),
                        userId)));

        return Response.accepted()
                .entity(Map.of("message", "Building pubmed pairs"))
                .build();
    }

    @POST
    @Path("/search-pubmed-ids-by-pairs")
    @ActivateRequestContext
    public Response searchPairs(
            @Valid SearchPairsByPipelineRequest request
    ) {

        String userId = sessionUtils.getUserId();
        runAsyncTask("searching pubmed pairs", () ->
                searchPubmedByPairs.execute(request.pipelineId(), request.retmax(), userId));

        return Response.accepted()
                .entity(Map.of("message", "Searching pubmed IDS by pairs"))
                .build();
    }

    @POST
    @Path("/search-pubtator-by-pmids")
    @ActivateRequestContext
    public Response searchPubtatorByPmids(
            @Valid SearchPubtatorByPipelineRequest request
    ) {

        String userId = sessionUtils.getUserId();
        runAsyncTask("searching PubTator by pmids", () ->
                searchPubtatorByPmids.execute(request.pipelineId(), userId));

        return Response.accepted()
                .entity(Map.of("message", "Searching PubTator by pmids"))
                .build();
    }

    @POST
    @Path("/generate-kb")
    @ActivateRequestContext
    public Response generateKb(
            @Valid SearchPubtatorByPipelineRequest request
    ) {

        String userId = sessionUtils.getUserId();
        runAsyncTask("generating KB for pipeline", () ->
                generateKbForPipeline.execute(request.pipelineId(), userId));

        return Response.accepted()
                .entity(Map.of("message", "Knowledge base generation pipeline started"))
                .build();
    }

    @POST
    @Path("/generate-aligned-objects")
    @ActivateRequestContext
    public Response generateAlignedObjects(
            @Valid GenerateAlignedObjectsRequest request
    ) {

        String userId = sessionUtils.getUserId();
        List<ExpertObjectConfig> expertObjects = ExpertObjectConfigMapper.requestListToModel(request.expertObjects());
        runAsyncTask("generating aligned objects", () ->
                generateAlignedObjects.execute(request.pipelineId(), expertObjects, userId));

        return Response.accepted()
                .entity(Map.of("message", "Aligned objects generation started"))
                .build();
    }

    @GET
    @Path("/kb-objects/{pipelineId}")
    public Response getKbObjects(
            @PathParam("pipelineId") String pipelineId,
            @QueryParam("page") @DefaultValue("0") int page,
            @QueryParam("size") @DefaultValue("50") int size
    ) {
        log.info("Request to get kb_objects for pipelineId=[{}], page=[{}], size=[{}]",
                LogSanitizer.sanitize(pipelineId), page, size);
        var paginatedResult = getPaginatedKbObjects.execute(pipelineId, page, size);
        return Response.ok(paginatedResult).build();
    }

    @GET
    @Path("/kb-objects/{pipelineId}/by-name/{name}")
    public Response getKbObjectByName(
            @PathParam("pipelineId") @NotBlank String pipelineId,
            @PathParam("name") @NotBlank String name
    ) {
        log.info("Request to get kb_object for pipelineId=[{}], name=[{}]",
                LogSanitizer.sanitize(pipelineId), LogSanitizer.sanitize(name));
        return getKbObjectByName.execute(pipelineId, name)
                .map(result -> Response.ok(result).build())
                .orElseGet(() -> Response.status(Response.Status.NOT_FOUND)
                        .entity(Map.of("message", "KB object not found for pipelineId: " + pipelineId + " and name: " + name))
                        .build());
    }

    @GET
    @Path("/kb-objects/{pipelineId}/all")
    public Response getAllKbObjects(@PathParam("pipelineId") String pipelineId) {
        log.info("Request to get all kb_objects for pipelineId=[{}]", LogSanitizer.sanitize(pipelineId));
        var objects = getAllKbObjectsByPipeline.execute(pipelineId);
        return Response.ok(objects).build();
    }

    @PATCH
    @Path("/kb-objects/{pipelineId}/roles")
    public Response updateKbObjectRoles(
            @PathParam("pipelineId") @NotBlank String pipelineId,
            @NotNull Map<String, List<String>> rolesMap
    ) {
        log.info("Request to update kb_object roles for pipelineId=[{}], count=[{}]",
                LogSanitizer.sanitize(pipelineId), rolesMap.size());
        updateKbObjectRoles.execute(pipelineId, rolesMap);
        return Response.ok(Map.of("message", "Roles updated successfully in kb_objects")).build();
    }

    @DELETE
    @Path("/kb-objects/{pipelineId}/roles")
    public Response resetKbObjectRoles(@PathParam("pipelineId") String pipelineId) {
        log.info("Request to reset kb_object roles for pipelineId=[{}]", LogSanitizer.sanitize(pipelineId));
        resetKbObjectRoles.execute(pipelineId);
        return Response.ok(Map.of("message", "Roles reset successfully in kb_objects")).build();
    }

    @GET
    @Path("/synonyms/{pipelineId}")
    public Response getSynonyms(
            @PathParam("pipelineId") String pipelineId,
            @QueryParam("page") @DefaultValue("0") int page,
            @QueryParam("size") @DefaultValue("50") int size
    ) {
        return getKbObjects(pipelineId, page, size);
    }

    @GET
    @Path("/synonyms/{pipelineId}/by-name/{name}")
    public Response getSynonymsByName(
            @PathParam("pipelineId") String pipelineId,
            @PathParam("name") String name
    ) {
        return getKbObjectByName(pipelineId, name);
    }

    @GET
    @Path("/kb-events/{pipelineId}/by-term/{term}")
    public Response getKbEventsByTerm(
            @PathParam("pipelineId") @NotBlank String pipelineId,
            @PathParam("term") @NotBlank String term
    ) {
        log.info("Request to get kb_events for pipelineId=[{}], term=[{}]",
                LogSanitizer.sanitize(pipelineId), LogSanitizer.sanitize(term));
        var events = getKbEventsByTerm.execute(pipelineId, term);
        return Response.ok(events).build();
    }

    @GET
    @Path("/kb-events/{pipelineId}")
    public Response getKbEventsByPipeline(
            @PathParam("pipelineId") @NotBlank String pipelineId
    ) {
        log.info("Request to get all kb_events for pipelineId=[{}]", LogSanitizer.sanitize(pipelineId));
        var events = getKbEventsByPipeline.execute(pipelineId);
        return Response.ok(events).build();
    }

    @POST
    @Path("/kb-events/{pipelineId}/by-restriction")
    public Response getKbEventsByRestriction(
            @PathParam("pipelineId") @NotBlank String pipelineId,
            @Valid KbEventsByRestrictionRequest request
    ) {
        log.info("Request to get kb_events by restriction for pipelineId=[{}], restrictionLevel=[{}]",
                LogSanitizer.sanitize(pipelineId),
                request != null ? LogSanitizer.sanitize(request.restrictionLevel()) : "null");
        String level = request != null ? request.restrictionLevel() : null;
        List<String> objects = request != null ? request.alignedObjects() : null;
        var events = getKbEventsByRestriction.execute(pipelineId, level, objects);
        return Response.ok(events).build();
    }

    @GET
    @Path("/aligned-results/{pipelineId}")
    public Response getAlignedResults(@PathParam("pipelineId") String pipelineId) {
        log.info("Request to get aligned results for pipelineId=[{}]", LogSanitizer.sanitize(pipelineId));
        return getAlignedResults.execute(pipelineId)
                .map(result -> Response.ok(result).build())
                .orElseGet(() -> Response.status(Response.Status.NOT_FOUND)
                        .entity(Map.of("message", "Aligned results not found for pipelineId: " + pipelineId))
                        .build());
    }

    @POST
    @Path("/publications/by-pmids")
    public Response getPublicationsByPmids(@Valid GetPublicationsByPmidsRequest request) {
        log.info("Request to get publications for {} PMIDs", request.pmids() != null ? request.pmids().size() : 0);
        var publications = getPublicationsByPmids.execute(request.pmids());
        return Response.ok(publications).build();
    }

    @POST
    @Path("/kb-config")
    @ActivateRequestContext
    public Response saveKbConfig(@Valid KbConfigRequest request) {
        String userId = sessionUtils.getUserId();
        if (userId == null || userId.isBlank()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("message", "x-user-id header is required"))
                    .build();
        }
        try {
            KbConfigSaveResult result = saveKbConfig.execute(
                    new SaveKbConfigCommand(request.pipelineId(), request.restrictionLevel(), userId));
            Response.Status status = result.created() ? Response.Status.CREATED : Response.Status.OK;
            return Response.status(status)
                    .entity(KbConfigMapper.modelToResponse(result.config()))
                    .build();
        } catch (IllegalArgumentException e) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("message", e.getMessage()))
                    .build();
        }
    }

    @GET
    @Path("/kb-config/{pipelineId}")
    public Response getKbConfig(@PathParam("pipelineId") @NotBlank String pipelineId) {
        try {
            var config = getKbConfig.execute(pipelineId);
            return Response.ok(KbConfigMapper.modelToResponse(config)).build();
        } catch (NoSuchElementException e) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity(Map.of("message", e.getMessage()))
                    .build();
        } catch (IllegalArgumentException e) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("message", e.getMessage()))
                    .build();
        }
    }

    @POST
    @Path("/find-roles")
    @ActivateRequestContext
    public Response findRoles(@Valid FindRolesRequest request) {
        String userId = sessionUtils.getUserId();
        if (userId == null || userId.isBlank()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("message", "x-user-id header is required"))
                    .build();
        }
        FindRolesCommand command = new FindRolesCommand(request.pipelineId(), request.alignedObjects(), userId);
        runAsyncTask("finding biological roles", () -> findRoles.execute(command));
        return Response.accepted()
                .entity(Map.of("message", "Find roles process initiated", "pipelineId", request.pipelineId()))
                .build();
    }

    @GET
    @Path("/biological-objects/{pipelineId}")
    public Response getBiologicalObjects(@PathParam("pipelineId") @NotBlank String pipelineId) {
        try {
            var objects = getBiologicalObjects.execute(pipelineId).stream()
                    .map(KbObjectMapper::modelToResponse)
                    .toList();
            return Response.ok(objects).build();
        } catch (NoSuchElementException e) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity(Map.of("message", e.getMessage()))
                    .build();
        } catch (IllegalArgumentException e) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("message", e.getMessage()))
                    .build();
        }
    }

    @PUT
    @Path("/biological-objects/{pipelineId}")
    @ActivateRequestContext
    public Response updateBiologicalObjects(
            @PathParam("pipelineId") @NotBlank String pipelineId,
            @Valid UpdateBiologicalObjectsRequest request) {
        String userId = sessionUtils.getUserId();
        if (userId == null || userId.isBlank()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("message", "x-user-id header is required"))
                    .build();
        }
        UpdateBiologicalObjectsCommand command = new UpdateBiologicalObjectsCommand(
                pipelineId, request.roles(), userId);
        runAsyncTask("updating biological objects roles", () -> updateBiologicalObjects.execute(command));
        return Response.accepted()
                .entity(Map.of(
                        "message", "Update biological objects roles process initiated",
                        "pipelineId", pipelineId))
                .build();
    }

    @POST
    @Path("/biological-objects/{pipelineId}/reset")
    @ActivateRequestContext
    public Response resetBiologicalObjectsRoles(@PathParam("pipelineId") @NotBlank String pipelineId) {
        String userId = sessionUtils.getUserId();
        if (userId == null || userId.isBlank()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("message", "x-user-id header is required"))
                    .build();
        }
        try {
            resetBiologicalObjectsRoles.execute(pipelineId);
            return Response.ok(Map.of(
                    "message", "Biological object roles reset successfully",
                    "pipelineId", pipelineId))
                    .build();
        } catch (NoSuchElementException e) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity(Map.of("message", e.getMessage()))
                    .build();
        } catch (IllegalArgumentException e) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("message", e.getMessage()))
                    .build();
        }
    }

    private void runAsyncTask(String taskName, Runnable action) {
        CompletableFuture.runAsync(() -> {
            try {
                action.run();
            } catch (Exception e) {
                log.error("Error {}", taskName, e);
            }
        }, executor);
    }

}
