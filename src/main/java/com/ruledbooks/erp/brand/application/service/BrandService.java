package com.ruledbooks.erp.brand.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruledbooks.erp.brand.application.dto.BrandDto;
import com.ruledbooks.erp.brand.domain.exception.BrandExceptions;
import com.ruledbooks.erp.brand.domain.model.Brand;
import com.ruledbooks.erp.brand.domain.repository.BrandRepository;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class BrandService {
    private static final int MAX_PAGE_SIZE=100;
    private final BrandRepository repository; private final AuditLogWriter audit; private final ObjectMapper objectMapper;
    public BrandService(BrandRepository repository, AuditLogWriter audit, ObjectMapper objectMapper){this.repository=repository;this.audit=audit;this.objectMapper=objectMapper;}
    @Transactional public BrandDto.BrandResponse create(BrandDto.CreateBrandRequest request){Long org=org();String name=required(request.name());if(repository.existsByNameAndOrganizationId(name,org))throw new BrandExceptions.AlreadyExists(name);OffsetDateTime now=OffsetDateTime.now();Brand saved=repository.create(new Brand(null,org,name,true,0L,now,now));audit.write(org,userId(),"BRAND",saved.getId(),"CREATE",null,json(saved));return response(saved);}
    @Transactional(readOnly=true) public BrandDto.BrandResponse get(Long id){return response(repository.findByIdAndOrganizationId(id,org()).orElseThrow(()->new BrandExceptions.NotFound(id)));}
    @Transactional(readOnly=true) public PageResponse<BrandDto.BrandResponse> list(int page,int size,String search){validatePage(page,size);Long org=org();long total=repository.countByOrganizationId(org,search);List<BrandDto.BrandResponse> content=repository.findAllByOrganizationId(org,size,page*size,search).stream().map(this::response).toList();return PageResponse.of(content,page,size,total);}
    @Transactional public BrandDto.BrandResponse update(Long id,BrandDto.UpdateBrandRequest request){Long org=org();Brand old=repository.findByIdAndOrganizationId(id,org).orElseThrow(()->new BrandExceptions.NotFound(id));String name=required(request.name());if(!name.equals(old.getName())&&repository.existsByNameAndOrganizationId(name,org))throw new BrandExceptions.AlreadyExists(name);Brand changed=new Brand(id,org,name,request.isActive(),old.getVersion(),old.getCreatedAt(),OffsetDateTime.now());Brand saved=repository.update(changed,request.expectedVersion()).orElseThrow(()->new BrandExceptions.VersionConflict(id));audit.write(org,userId(),"BRAND",id,"UPDATE",json(old),json(saved));return response(saved);}
    private Long org(){return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new);} private Long userId(){return CurrentUserContext.getCurrentUserId().orElse(null);} private String required(String s){return s.trim();}
    private void validatePage(int p,int s){if(p<0)throw new IllegalArgumentException("Page must be greater than or equal to zero");if(s<=0||s>MAX_PAGE_SIZE)throw new IllegalArgumentException("Page size must be between 1 and "+MAX_PAGE_SIZE);}
    private BrandDto.BrandResponse response(Brand b){return new BrandDto.BrandResponse(b.getId(),b.getOrganizationId(),b.getName(),b.isActive(),b.getVersion(),b.getCreatedAt(),b.getUpdatedAt());}
    private String json(Brand b){try{Map<String,Object> m=new LinkedHashMap<>();m.put("id",b.getId());m.put("organizationId",b.getOrganizationId());m.put("name",b.getName());m.put("active",b.isActive());m.put("version",b.getVersion());return objectMapper.writeValueAsString(m);}catch(JsonProcessingException e){throw new IllegalStateException("Unable to serialize brand audit snapshot",e);}}
}
