#!/usr/bin/env python3
"""Instrument the pinned virglrenderer without changing advertised caps."""
from pathlib import Path
import sys

p = Path(sys.argv[1]) / "src/vrend/vrend_renderer.c"
s = p.read_text()

def once(old, new):
    global s
    if s.count(old) != 1:
        raise SystemExit("Unexpected pinned source anchor: " + old[:80])
    s = s.replace(old, new)

once("""   vrend_clicbs->make_current(gl_context);
   gl_ver = epoxy_gl_version();

   /* enable error output as early as possible */""", """   vrend_clicbs->make_current(gl_context);
   gl_ver = epoxy_gl_version();
   fprintf(stderr, "HOST_INIT epoxy_gl_version=%d requested=%d.%d desktop=%d\\n",
           gl_ver, ctx_params.major_ver, ctx_params.minor_ver, epoxy_is_desktop_gl());
   const GLubyte *mj_version = glGetString(GL_VERSION);
   const GLubyte *mj_renderer = glGetString(GL_RENDERER);
   const GLubyte *mj_glsl = glGetString(GL_SHADING_LANGUAGE_VERSION);
   fprintf(stderr, "HOST_GL_VERSION=%s\\nHOST_GL_RENDERER=%s\\nHOST_GLSL=%s\\n",
           mj_version ? (const char *)mj_version : "(null)",
           mj_renderer ? (const char *)mj_renderer : "(null)",
           mj_glsl ? (const char *)mj_glsl : "(null)");
   fflush(stderr);

   /* enable error output as early as possible */""")

once("""   vrend_renderer_fill_caps_v1(gl_ver, gles_ver, caps);

   if (!fill_capset2)
      return;

   vrend_renderer_fill_caps_v2(gl_ver, gles_ver, caps);""", """   vrend_renderer_fill_caps_v1(gl_ver, gles_ver, caps);
   fprintf(stderr, "HOST_CAPSET id=%u requested_version=%u max_version=%u gl=%d gles=%d glsl_level=%u\\n",
           set, version, caps->v1.max_version, gl_ver, gles_ver, caps->v1.glsl_level);
   fprintf(stderr, "HOST_CAPS1 ubo=%u instanceid=%u divisor=%u restart=%u timer_query=%u occlusion_query=%u multisample=%u independent_blend=%u cube_array=%u streamout_pause=%u indirect_draw=%u max_render_targets=%u max_uniform_blocks=%u max_texture_array_layers=%u\\n",
           (unsigned)caps->v1.bset.ubo, (unsigned)caps->v1.bset.instanceid,
           (unsigned)caps->v1.bset.vertex_element_instance_divisor,
           (unsigned)caps->v1.bset.primitive_restart, (unsigned)caps->v1.bset.timer_query,
           (unsigned)caps->v1.bset.occlusion_query, (unsigned)caps->v1.bset.texture_multisample,
           (unsigned)caps->v1.bset.indep_blend_enable, (unsigned)caps->v1.bset.cube_map_array,
           (unsigned)caps->v1.bset.streamout_pause_resume, (unsigned)caps->v1.bset.has_indirect_draw,
           caps->v1.max_render_targets, caps->v1.max_uniform_blocks, caps->v1.max_texture_array_layers);
   fflush(stderr);

   if (!fill_capset2)
      return;

   vrend_renderer_fill_caps_v2(gl_ver, gles_ver, caps);
   fprintf(stderr, "HOST_CAPS2 bits=0x%08x bits2=0x%08x feature_check=%u max_vertex_attribs=%u max_vertex_outputs=%u max_texture_2d=%u max_texture_3d=%u\\n",
           caps->v2.capability_bits, caps->v2.capability_bits_v2,
           caps->v2.host_feature_check_version, caps->v2.max_vertex_attribs,
           caps->v2.max_vertex_outputs, caps->v2.max_texture_2d_size, caps->v2.max_texture_3d_size);
   fflush(stderr);""")
p.write_text(s)
