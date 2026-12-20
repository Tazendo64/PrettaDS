with open("src/main.cpp") as f: m = f.read()
if "RenderTouchOverlay" not in m:
    ov = """struct RectF { float x, y, w, h; };
RectF bottomScreenGL{0,0,0,0};
void TouchBtn(const char* l, int id, ImVec2 p, ImVec2 s) { ImGui::SetCursorScreenPos(p); ImGui::Button(l, s); if (ImGui::IsItemActive()) LibretroCore::virtualButtons[id] = true; }
void RenderTouchOverlay(int w, int h) {
    std::memset(LibretroCore::virtualButtons, 0, 16);
    ImGui::SetNextWindowPos(ImVec2(0, 28)); ImGui::SetNextWindowSize(ImVec2(w, h - 28));
    ImGui::PushStyleColor(ImGuiCol_WindowBg, ImVec4(0,0,0,0));
    ImGui::PushStyleColor(ImGuiCol_Button, ImVec4(0.9f,0.9f,0.95f,0.28f));
    ImGui::PushStyleColor(ImGuiCol_ButtonActive, ImVec4(0.2f,0.6f,1.0f,0.75f));
    ImGui::PushStyleVar(ImGuiStyleVar_FrameRounding, 14.0f);
    ImGui::Begin("##T", nullptr, 1|2|4|8|32|64);
    float b = 54, px = 20, by = h - 200;
    TouchBtn("L",10,{px,40},{80,42}); TouchBtn("R",11,{w-px-80,40},{80,42});
    TouchBtn("^",4,{px+b,by},{b,b}); TouchBtn("v",5,{px+b,by+b*2},{b,b}); TouchBtn("<",6,{px,by+b},{b,b}); TouchBtn(">",7,{px+b*2,by+b},{b,b});
    float rx = w - px - b*3;
    TouchBtn("X",9,{rx+b,by},{b,b}); TouchBtn("B",0,{rx+b,by+b*2},{b,b}); TouchBtn("Y",1,{rx,by+b},{b,b}); TouchBtn("A",8,{rx+b*2,by+b},{b,b});
    TouchBtn("SEL",2,{w*0.5f-95,h-50},{85,36}); TouchBtn("STA",3,{w*0.5f+10,h-50},{85,36});
    ImGui::End(); ImGui::PopStyleVar(); ImGui::PopStyleColor(3);
}
int main("""
    m = m.replace("int main(", ov)
    m = m.replace("ImGui::Render();", "RenderTouchOverlay(w, h);\n        ImGui::Render();")
    m = m.replace("if (event.type == SDL_QUIT) running = false;",
        "if (event.type == SDL_QUIT) running = false;\n"
        "            if (event.type == SDL_MOUSEBUTTONUP) LibretroCore::touchPressed = false;\n"
        "            if ((event.type == SDL_MOUSEBUTTONDOWN || event.type == SDL_MOUSEMOTION) && !ImGui::GetIO().WantCaptureMouse && state.currentConsole != ConsoleType::GBA) {\n"
        "                bool dn = (event.type == SDL_MOUSEBUTTONDOWN) || (event.motion.state & SDL_BUTTON_LMASK);\n"
        "                float mx = event.button.x, my = h - event.button.y;\n"
        "                if (dn && mx >= bottomScreenGL.x && mx <= bottomScreenGL.x+bottomScreenGL.w && my >= bottomScreenGL.y && my <= bottomScreenGL.y+bottomScreenGL.h) {\n"
        "                    LibretroCore::touchPressed = true;\n"
        "                    LibretroCore::touchX = (int16_t)(((mx-bottomScreenGL.x)/bottomScreenGL.w*2.0f-1.0f)*32767.0f);\n"
        "                    LibretroCore::touchY = (int16_t)(((1.0f-(my-bottomScreenGL.y)/bottomScreenGL.h)*2.0f-1.0f)*32767.0f);\n"
        "                } else LibretroCore::touchPressed = false;\n"
        "            }")
    m = m.replace("DrawQuadTex(LibretroCore::videoTex, w * 0.28f, availH * 0.04f, w * 0.44f, availH * 0.44f, 0.0f, 0.5f, 1.0f, 1.0f);",
        "bottomScreenGL = {w * 0.28f, availH * 0.04f, w * 0.44f, availH * 0.44f};\n                DrawQuadTex(LibretroCore::videoTex, bottomScreenGL.x, bottomScreenGL.y, bottomScreenGL.w, bottomScreenGL.h, 0.0f, 0.5f, 1.0f, 1.0f);")
    open("src/main.cpp", "w").write(m)
