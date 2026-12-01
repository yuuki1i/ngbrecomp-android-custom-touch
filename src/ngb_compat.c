/* The pad's hooks into the settings rows: this build keeps the hurricane menu's own pages, so the
 * pad's row API answers nothing -- its editor is reached from the pad's own centre button. */
#include <stddef.h>

int ngb_menu_touch_blocked(void) { return 0; }
int ngb_menu_row_get(int row) { (void)row; return 0; }
void ngb_menu_row_change(int row, int dir) { (void)row; (void)dir; }
void ngb_menu_row_value(int row, char *out, size_t n) { (void)row; if (out && n) out[0] = 0; }
void ngb_menu_request_touch_editor(void) { }
