/* The pad's hooks into the settings rows and the effects' sliders: this build keeps the hurricane
 * menu's own pages (src/ingame_menu.c, src/pause_tab.c as their author wrote them), so the pad's
 * row API and the effect tuning answer the game's own values. */
#include <stddef.h>

volatile int ngb_fx_dump_on;   /* src/fx_dump.c reads it at every draw */

int ngb_fx_trail(void) { return 100; }
int ngb_fx_on(void) { return 0; }
int ngb_fx_on_set(int on) { (void)on; return 0; }
int ngb_fx_tint(int which) { (void)which; return 100; }
void ngb_fx_tint_set(int which, int value) { (void)which; (void)value; }
int ngb_fx_dump(void) { return 0; }
void ngb_fx_dump_done(void) { }

int ngb_touch_bind_count(void) { return 0; }
int ngb_touch_bind_slot(void) { return 0; }
void ngb_touch_bind_slot_change(int dir) { (void)dir; }
const char *ngb_touch_bind_name(int action) { (void)action; return ""; }
int ngb_touch_bind_value(int action) { (void)action; return -1; }
void ngb_touch_bind_capture(int action) { (void)action; }
int ngb_touch_bind_capturing(void) { return 0; }

int ngb_menu_touch_blocked(void) { return 0; }
int ngb_menu_row_get(int row) { (void)row; return 0; }
void ngb_menu_row_change(int row, int dir) { (void)row; (void)dir; }
void ngb_menu_row_value(int row, char *out, size_t n) { (void)row; if (out && n) out[0] = 0; }
void ngb_menu_request_touch_editor(void) { }
