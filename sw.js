// ========================================
// SJAM - GOOGLE CHROME SERVICE WORKER
// ========================================

self.addEventListener('install',event=>{

  event.waitUntil(

    self.skipWaiting()

  );

});


self.addEventListener('activate',event=>{

  event.waitUntil(

    self.clients.claim()

  );

});


// APABILA NOTIFIKASI DITEKAN

self.addEventListener('notificationclick',event=>{

  event.notification.close();

  const data = event.notification.data || {};

  const target = new URL(

    './',

    self.registration.scope

  );

  event.waitUntil(

    (async()=>{

      const windows = await self.clients.matchAll({

        type:'window',

        includeUncontrolled:true

      });

      for(const client of windows){

        const url = new URL(client.url);

        if(

          url.origin === target.origin &&

          (

            url.pathname === target.pathname ||

            url.pathname === target.pathname+'index.html'

          )

        ){

          const focused = await client.focus();

          focused.postMessage({

            type:'SJAM_ARRIVAL',

            tripId:data.tripId || '',

            rev:data.rev || ''

          });

          return;

        }

      }

      await self.clients.openWindow(target.href);

    })()

  );

});
