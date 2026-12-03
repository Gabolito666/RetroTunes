package com.crud_relacional.com.repositorio;

import com.crud_relacional.com.entidades.ArtistaEmpresa;
import com.crud_relacional.com.entidades.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ArtistaEmpresaRepository extends JpaRepository<ArtistaEmpresa, Long> {
    Optional<ArtistaEmpresa> findByUsuario(Usuario usuario);

    @Query("SELECT a FROM ArtistaEmpresa a WHERE UPPER(a.tipo_entidad) = UPPER(:tipo) ORDER BY a.nombre_comercial ASC")
    List<ArtistaEmpresa> findByTipoEntidad(@Param("tipo") String tipo);

    @Query("SELECT a FROM ArtistaEmpresa a WHERE UPPER(a.tipo_entidad) = 'ARTISTA' AND LOWER(a.nombre_comercial) = LOWER(:nombre)")
    Optional<ArtistaEmpresa> findArtistaByNombreExacto(@Param("nombre") String nombre);

    @Query("SELECT DISTINCT a FROM ProductoMusica p JOIN p.artista a WHERE p.discografica.id_entidad = :idDiscografica ORDER BY a.nombre_comercial ASC")
    List<ArtistaEmpresa> findArtistasByDiscografica(@Param("idDiscografica") Long idDiscografica);
}
